package com.slsmart.media.service;

import static org.assertj.core.api.Assertions.assertThat;

import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class ExifOrientationTest {

    @Test
    void missingOrMalformedExifDefaultsToNormal() {
        assertThat(ExifOrientation.read(new byte[] {(byte) 0xFF, (byte) 0xD8})).isEqualTo(ExifOrientation.NORMAL);
        assertThat(ExifOrientation.read(jpeg(new byte[] {(byte) 0xFF, (byte) 0xDA, 0x00, 0x02}))).isEqualTo(1);
        assertThat(ExifOrientation.read(jpeg(new byte[] {(byte) 0xFF, (byte) 0xD9}))).isEqualTo(1);
        assertThat(ExifOrientation.read(jpeg(new byte[] {0x00, 0x00, 0x00, 0x00}))).isEqualTo(1);
        assertThat(ExifOrientation.read(jpeg(segment(0xE1, 0x00, 0x08, "Hello".getBytes())))).isEqualTo(1);
        assertThat(ExifOrientation.read(new byte[] {(byte) 0xFF, (byte) 0xD8, (byte) 0xFF, (byte) 0xE1, 0x00, 0x10}))
                .isEqualTo(1);
    }

    @Test
    void readsOrientationFromBigAndLittleEndianTiff() {
        assertThat(ExifOrientation.read(jpegWithOrientation(true, 6))).isEqualTo(6);
        assertThat(ExifOrientation.read(jpegWithOrientation(false, 8))).isEqualTo(8);
        assertThat(ExifOrientation.read(jpegWithOrientation(true, 9))).isEqualTo(1);
        assertThat(ExifOrientation.read(jpegWithTag(true, 0x010F, 1))).isEqualTo(1);
    }

    @Test
    void skipsPrecedingSegmentsAndRejectsBrokenTiff() {
        byte[] jfif = segment(0xE0, 0x00, 0x10, new byte[14]);
        byte[] withJfif = jpeg(concat(jfif, app1(tiff(true, 0x0112, 3))));
        assertThat(ExifOrientation.read(withJfif)).isEqualTo(3);

        byte[] badEndian = jpeg(app1(new byte[] {'X', 'Y', 0, 0x2A, 0, 0, 0, 8}));
        assertThat(ExifOrientation.read(badEndian)).isEqualTo(1);

        byte[] shortIfd = new byte[8];
        shortIfd[0] = 'M';
        shortIfd[1] = 'M';
        shortIfd[2] = 0x00;
        shortIfd[3] = 0x2A;
        shortIfd[4] = 0;
        shortIfd[5] = 0;
        shortIfd[6] = 0;
        shortIfd[7] = 2;
        assertThat(ExifOrientation.read(jpeg(app1(shortIfd)))).isEqualTo(1);
    }

    @ParameterizedTest
    @ValueSource(ints = {1, 2, 3, 4, 5, 6, 7, 8, 9})
    void applyRotatesPixelsForDisplay(int orientation) {
        BufferedImage source = new BufferedImage(2, 2, BufferedImage.TYPE_INT_RGB);
        source.setRGB(0, 0, 0xFF0000);
        source.setRGB(1, 0, 0x00FF00);
        source.setRGB(0, 1, 0x0000FF);
        source.setRGB(1, 1, 0xFFFFFF);

        BufferedImage result = ExifOrientation.apply(source, orientation);
        if (orientation < 2 || orientation > 8) {
            assertThat(result).isSameAs(source);
            return;
        }
        boolean swap = orientation >= 5;
        assertThat(result.getWidth()).isEqualTo(swap ? 2 : 2);
        assertThat(result.getHeight()).isEqualTo(swap ? 2 : 2);
        assertThat(result.getRGB(destX(orientation, 0, 0, 2, 2), destY(orientation, 0, 0, 2, 2)))
                .isEqualTo(source.getRGB(0, 0));
        assertThat(result.getRGB(destX(orientation, 1, 0, 2, 2), destY(orientation, 1, 0, 2, 2)))
                .isEqualTo(source.getRGB(1, 0));
    }

    private static int destX(int orientation, int x, int y, int w, int h) {
        return switch (orientation) {
            case 2 -> w - 1 - x;
            case 3 -> w - 1 - x;
            case 4 -> x;
            case 5 -> y;
            case 6 -> h - 1 - y;
            case 7 -> h - 1 - y;
            default -> y;
        };
    }

    private static int destY(int orientation, int x, int y, int w, int h) {
        return switch (orientation) {
            case 2 -> y;
            case 3 -> h - 1 - y;
            case 4 -> h - 1 - y;
            case 5 -> x;
            case 6 -> x;
            case 7 -> w - 1 - x;
            default -> w - 1 - x;
        };
    }

    private static byte[] jpegWithOrientation(boolean bigEndian, int orientation) {
        return jpeg(app1(tiff(bigEndian, 0x0112, orientation)));
    }

    private static byte[] jpegWithTag(boolean bigEndian, int tag, int value) {
        return jpeg(app1(tiff(bigEndian, tag, value)));
    }

    private static byte[] tiff(boolean bigEndian, int tag, int value) {
        byte[] tiff = new byte[22];
        if (bigEndian) {
            tiff[0] = 'M';
            tiff[1] = 'M';
            tiff[3] = 0x2A;
            tiff[7] = 8;
            tiff[9] = 1;
            tiff[10] = (byte) (tag >> 8);
            tiff[11] = (byte) tag;
            tiff[13] = 3;
            tiff[17] = 1;
            tiff[19] = (byte) value;
        } else {
            tiff[0] = 'I';
            tiff[1] = 'I';
            tiff[2] = 0x2A;
            tiff[4] = 8;
            tiff[8] = 1;
            tiff[10] = (byte) tag;
            tiff[11] = (byte) (tag >> 8);
            tiff[12] = 3;
            tiff[14] = 1;
            tiff[18] = (byte) value;
        }
        return tiff;
    }

    private static byte[] app1(byte[] tiff) {
        byte[] payload = concat("Exif\0\0".getBytes(), tiff);
        int length = payload.length + 2;
        return concat(new byte[] {(byte) 0xFF, (byte) 0xE1, (byte) (length >> 8), (byte) length}, payload);
    }

    private static byte[] segment(int marker, int lenHi, int lenLo, byte[] payload) {
        return concat(new byte[] {(byte) 0xFF, (byte) marker, (byte) lenHi, (byte) lenLo}, payload);
    }

    private static byte[] jpeg(byte[] body) {
        return concat(new byte[] {(byte) 0xFF, (byte) 0xD8}, body, new byte[] {(byte) 0xFF, (byte) 0xD9});
    }

    private static byte[] concat(byte[]... parts) {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        try {
            for (byte[] part : parts) {
                out.write(part);
            }
        } catch (IOException ex) {
            throw new UncheckedIOException(ex);
        }
        return out.toByteArray();
    }
}
