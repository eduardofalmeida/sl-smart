package com.slsmart.media.service;

import com.slsmart.media.domain.ImageFormat;
import com.slsmart.media.domain.ImageSize;
import com.slsmart.shared.exception.ApiException;
import com.slsmart.shared.exception.ErrorCode;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.Iterator;
import javax.imageio.IIOImage;
import javax.imageio.ImageIO;
import javax.imageio.ImageReader;
import javax.imageio.ImageWriteParam;
import javax.imageio.ImageWriter;
import javax.imageio.stream.ImageInputStream;
import javax.imageio.stream.MemoryCacheImageOutputStream;
import org.springframework.stereotype.Component;

/**
 * Valida e normaliza imagens enviadas. O formato é identificado pelo conteúdo (não pelo nome ou pelo
 * Content-Type informado), as dimensões são verificadas antes da decodificação completa (proteção
 * contra "bombas de descompressão") e a imagem é sempre regravada: metadados (EXIF, GPS) e conteúdo
 * estranho anexado ao arquivo são descartados.
 */
@Component
public class ImageProcessor {

    static final long MAX_PIXELS = 40_000_000L;
    static final int MIN_SIDE = 64;
    private static final float JPEG_QUALITY = 0.85f;

    static {
        ImageIO.setUseCache(false);
        ImageIO.scanForPlugins();
    }

    public record ProcessedImage(ImageFormat format, int width, int height, byte[] large, byte[] small) {
    }

    enum SourceFormat { JPEG, PNG, WEBP }

    public ProcessedImage process(byte[] data) {
        if (data == null || data.length == 0) {
            throw invalid("O arquivo enviado está vazio.");
        }
        SourceFormat source = detect(data);
        BufferedImage decoded = decode(data);
        boolean alpha = source != SourceFormat.JPEG && decoded.getColorModel().hasAlpha();
        ImageFormat format = alpha ? ImageFormat.PNG : ImageFormat.JPG;
        int orientation = source == SourceFormat.JPEG ? ExifOrientation.read(data) : ExifOrientation.NORMAL;

        BufferedImage large = ExifOrientation.apply(resize(decoded, ImageSize.LARGE.maxSide(), alpha), orientation);
        BufferedImage small = ExifOrientation.apply(resize(decoded, ImageSize.SMALL.maxSide(), alpha), orientation);
        return new ProcessedImage(format, large.getWidth(), large.getHeight(), encode(large, format), encode(small, format));
    }

    static SourceFormat detect(byte[] data) {
        if (startsWith(data, 0, 0xFF, 0xD8, 0xFF)) {
            return SourceFormat.JPEG;
        }
        if (startsWith(data, 0, 0x89, 'P', 'N', 'G', 0x0D, 0x0A, 0x1A, 0x0A)) {
            return SourceFormat.PNG;
        }
        if (startsWith(data, 0, 'R', 'I', 'F', 'F') && startsWith(data, 8, 'W', 'E', 'B', 'P')) {
            return SourceFormat.WEBP;
        }
        throw new ApiException(ErrorCode.UNSUPPORTED_MEDIA_TYPE, "Envie uma imagem nos formatos JPEG, PNG ou WebP.");
    }

    private static BufferedImage decode(byte[] data) {
        try (ImageInputStream input = ImageIO.createImageInputStream(new ByteArrayInputStream(data))) {
            Iterator<ImageReader> readers = ImageIO.getImageReaders(input);
            if (!readers.hasNext()) {
                throw invalid("Não foi possível ler a imagem enviada.");
            }
            ImageReader reader = readers.next();
            try {
                reader.setInput(input, true, true);
                long width = reader.getWidth(0);
                long height = reader.getHeight(0);
                if (width * height > MAX_PIXELS) {
                    throw invalid("A imagem é grande demais (máximo de 40 megapixels).");
                }
                if (width < MIN_SIDE || height < MIN_SIDE) {
                    throw invalid("A imagem é pequena demais (mínimo de " + MIN_SIDE + " x " + MIN_SIDE + " pixels).");
                }
                return reader.read(0);
            } finally {
                reader.dispose();
            }
        } catch (IOException | RuntimeException ex) {
            if (ex instanceof ApiException api) {
                throw api;
            }
            throw invalid("Não foi possível ler a imagem enviada. Verifique se o arquivo não está corrompido.");
        }
    }

    /** Reduz (nunca amplia) para caber em {@code maxSide}, em etapas para preservar a qualidade. */
    static BufferedImage resize(BufferedImage source, int maxSide, boolean alpha) {
        int type = alpha ? BufferedImage.TYPE_INT_ARGB : BufferedImage.TYPE_INT_RGB;
        double scale = Math.min(1.0, (double) maxSide / Math.max(source.getWidth(), source.getHeight()));
        int targetW = Math.max(1, (int) Math.round(source.getWidth() * scale));
        int targetH = Math.max(1, (int) Math.round(source.getHeight() * scale));

        BufferedImage current = source;
        int w = source.getWidth();
        int h = source.getHeight();
        do {
            w = Math.max(targetW, w / 2);
            h = Math.max(targetH, h / 2);
            current = draw(current, w, h, type, alpha);
        } while (w != targetW || h != targetH);
        return current;
    }

    private static BufferedImage draw(BufferedImage source, int w, int h, int type, boolean alpha) {
        BufferedImage target = new BufferedImage(w, h, type);
        Graphics2D g = target.createGraphics();
        try {
            if (!alpha) {
                g.setColor(Color.WHITE);
                g.fillRect(0, 0, w, h);
            }
            g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC);
            g.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);
            g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            g.drawImage(source, 0, 0, w, h, null);
        } finally {
            g.dispose();
        }
        return target;
    }

    private static byte[] encode(BufferedImage image, ImageFormat format) {
        ImageWriter writer = ImageIO.getImageWritersByFormatName(format == ImageFormat.JPG ? "jpeg" : "png").next();
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        try (MemoryCacheImageOutputStream stream = new MemoryCacheImageOutputStream(out)) {
            writer.setOutput(stream);
            ImageWriteParam param = writer.getDefaultWriteParam();
            if (format == ImageFormat.JPG) {
                param.setCompressionMode(ImageWriteParam.MODE_EXPLICIT);
                param.setCompressionQuality(JPEG_QUALITY);
            }
            writer.write(null, new IIOImage(image, null, null), param);
        } catch (IOException ex) {
            throw new UncheckedIOException(ex);
        } finally {
            writer.dispose();
        }
        return out.toByteArray();
    }

    private static boolean startsWith(byte[] data, int offset, int... expected) {
        if (data.length < offset + expected.length) {
            return false;
        }
        for (int i = 0; i < expected.length; i++) {
            if ((data[offset + i] & 0xFF) != expected[i]) {
                return false;
            }
        }
        return true;
    }

    private static ApiException invalid(String message) {
        return new ApiException(ErrorCode.BUSINESS_RULE_VIOLATION, message);
    }
}
