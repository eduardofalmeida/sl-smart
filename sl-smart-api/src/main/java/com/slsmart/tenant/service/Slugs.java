package com.slsmart.tenant.service;

import java.text.Normalizer;
import java.util.Locale;

/** Geração de slugs públicos a partir de nomes (sem acentos, minúsculos, separados por hífen). */
final class Slugs {

    static final int MAX_LENGTH = 60;

    private Slugs() {
    }

    static String from(String text) {
        String ascii = Normalizer.normalize(text, Normalizer.Form.NFD).replaceAll("\\p{M}", "");
        String slug = ascii.toLowerCase(Locale.ROOT)
                .replaceAll("[^a-z0-9]+", "-")
                .replaceAll("(^-+|-+$)", "");
        if (slug.length() > MAX_LENGTH) {
            slug = slug.substring(0, MAX_LENGTH).replaceAll("-+$", "");
        }
        return slug.isEmpty() ? "loja" : slug;
    }

    /** Acrescenta um sufixo numérico respeitando o tamanho máximo. */
    static String withSuffix(String base, int suffix) {
        String tail = "-" + suffix;
        String head = base.length() + tail.length() > MAX_LENGTH
                ? base.substring(0, MAX_LENGTH - tail.length()).replaceAll("-+$", "")
                : base;
        return head + tail;
    }
}
