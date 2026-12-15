package com.slsmart.media.domain;

/** Tamanhos gerados para cada imagem enviada (maior lado, em pixels). */
public enum ImageSize {

    LARGE("lg", 1600),
    SMALL("sm", 400);

    private final String suffix;
    private final int maxSide;

    ImageSize(String suffix, int maxSide) {
        this.suffix = suffix;
        this.maxSide = maxSide;
    }

    public String suffix() {
        return suffix;
    }

    public int maxSide() {
        return maxSide;
    }
}
