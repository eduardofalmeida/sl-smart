package com.slsmart.media.service;

import java.awt.image.BufferedImage;

/**
 * Orientação EXIF de fotos JPEG (câmeras de celular gravam a foto "deitada" e indicam a rotação nos
 * metadados). Como os metadados são descartados ao regravar a imagem, a rotação é aplicada nos pixels.
 */
final class ExifOrientation {

    static final int NORMAL = 1;
    private static final int TAG_ORIENTATION = 0x0112;

    private ExifOrientation() {
    }

    /** Lê a orientação do segmento APP1/Exif; devolve {@link #NORMAL} se ausente ou malformada. */
    static int read(byte[] jpeg) {
        int pos = 2;
        while (pos + 4 <= jpeg.length) {
            if ((jpeg[pos] & 0xFF) != 0xFF) {
                return NORMAL;
            }
            int marker = jpeg[pos + 1] & 0xFF;
            if (marker == 0xDA || marker == 0xD9) {
                return NORMAL;
            }
            int length = u16(jpeg, pos + 2, true);
            if (length < 2 || pos + 2 + length > jpeg.length) {
                return NORMAL;
            }
            if (marker == 0xE1 && isExif(jpeg, pos + 4, length - 2)) {
                return orientationFromTiff(jpeg, pos + 10, length - 8);
            }
            pos += 2 + length;
        }
        return NORMAL;
    }

    /** Aplica a orientação (valores 2 a 8) e devolve a imagem na posição correta de exibição. */
    static BufferedImage apply(BufferedImage source, int orientation) {
        if (orientation < 2 || orientation > 8) {
            return source;
        }
        int w = source.getWidth();
        int h = source.getHeight();
        boolean swap = orientation >= 5;
        BufferedImage target = new BufferedImage(swap ? h : w, swap ? w : h, source.getType());
        for (int y = 0; y < h; y++) {
            for (int x = 0; x < w; x++) {
                int[] dest = destination(orientation, x, y, w, h);
                target.setRGB(dest[0], dest[1], source.getRGB(x, y));
            }
        }
        return target;
    }

    private static int[] destination(int orientation, int x, int y, int w, int h) {
        return switch (orientation) {
            case 2 -> new int[] {w - 1 - x, y};
            case 3 -> new int[] {w - 1 - x, h - 1 - y};
            case 4 -> new int[] {x, h - 1 - y};
            case 5 -> new int[] {y, x};
            case 6 -> new int[] {h - 1 - y, x};
            case 7 -> new int[] {h - 1 - y, w - 1 - x};
            default -> new int[] {y, w - 1 - x};
        };
    }

    private static boolean isExif(byte[] data, int offset, int length) {
        return length >= 6 && data[offset] == 'E' && data[offset + 1] == 'x' && data[offset + 2] == 'i'
                && data[offset + 3] == 'f' && data[offset + 4] == 0 && data[offset + 5] == 0;
    }

    private static int orientationFromTiff(byte[] data, int tiff, int length) {
        if (length < 8 || tiff + length > data.length) {
            return NORMAL;
        }
        boolean bigEndian;
        if (data[tiff] == 'M' && data[tiff + 1] == 'M') {
            bigEndian = true;
        } else if (data[tiff] == 'I' && data[tiff + 1] == 'I') {
            bigEndian = false;
        } else {
            return NORMAL;
        }
        long ifdOffset = u32(data, tiff + 4, bigEndian);
        if (ifdOffset < 8 || ifdOffset + 2 > length) {
            return NORMAL;
        }
        int ifd = tiff + (int) ifdOffset;
        int entries = u16(data, ifd, bigEndian);
        for (int i = 0; i < entries; i++) {
            int entry = ifd + 2 + i * 12;
            if (entry + 12 > tiff + length) {
                return NORMAL;
            }
            if (u16(data, entry, bigEndian) == TAG_ORIENTATION) {
                int value = u16(data, entry + 8, bigEndian);
                return value >= 1 && value <= 8 ? value : NORMAL;
            }
        }
        return NORMAL;
    }

    private static int u16(byte[] data, int offset, boolean bigEndian) {
        int a = data[offset] & 0xFF;
        int b = data[offset + 1] & 0xFF;
        return bigEndian ? (a << 8) | b : (b << 8) | a;
    }

    private static long u32(byte[] data, int offset, boolean bigEndian) {
        long high = u16(data, bigEndian ? offset : offset + 2, bigEndian);
        long low = u16(data, bigEndian ? offset + 2 : offset, bigEndian);
        return (high << 16) | low;
    }
}
