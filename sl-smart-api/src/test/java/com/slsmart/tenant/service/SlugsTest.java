package com.slsmart.tenant.service;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class SlugsTest {

    @Test
    void removesAccentsAndSymbols() {
        assertThat(Slugs.from("  Adega São João — Centro!! ")).isEqualTo("adega-sao-joao-centro");
        assertThat(Slugs.from("Bar & Restaurante 24h")).isEqualTo("bar-restaurante-24h");
    }

    @Test
    void fallsBackWhenNothingRemains() {
        assertThat(Slugs.from("¡¿!?")).isEqualTo("loja");
    }

    @Test
    void respectsMaximumLength() {
        String slug = Slugs.from("a".repeat(59) + " b c");

        assertThat(slug).hasSizeLessThanOrEqualTo(Slugs.MAX_LENGTH).doesNotEndWith("-");
    }

    @Test
    void suffixKeepsMaximumLength() {
        assertThat(Slugs.withSuffix("adega", 2)).isEqualTo("adega-2");
        String longSlug = Slugs.withSuffix("x".repeat(60), 12);
        assertThat(longSlug).hasSize(Slugs.MAX_LENGTH).endsWith("-12");
    }
}
