package com.slsmart.media.domain;

import java.util.Arrays;
import java.util.Optional;

/** Formatos gravados no armazenamento. Uploads em WebP são convertidos para um destes. */
public enum ImageFormat {

    JPG("jpg", "image/jpeg"),
    PNG("png", "image/png");

    private final String extension;
    private final String contentType;

    ImageFormat(String extension, String contentType) {
        this.extension = extension;
        this.contentType = contentType;
    }

    public String extension() {
        return extension;
    }

    public String contentType() {
        return contentType;
    }

    public static Optional<ImageFormat> fromExtension(String extension) {
        return Arrays.stream(values()).filter(f -> f.extension.equals(extension)).findFirst();
    }
}
