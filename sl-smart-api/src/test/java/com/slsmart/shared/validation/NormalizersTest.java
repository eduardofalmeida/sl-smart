package com.slsmart.shared.validation;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class NormalizersTest {

    @Test
    void postalCodeKeepsEightDigits() {
        assertThat(Normalizers.postalCode("19800-000")).isEqualTo("19800000");
        assertThat(Normalizers.postalCode("19800000")).isEqualTo("19800000");
        assertThat(Normalizers.postalCode("1980")).isNull();
        assertThat(Normalizers.postalCode(null)).isNull();
    }
}
