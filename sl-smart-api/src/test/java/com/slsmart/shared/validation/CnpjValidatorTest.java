package com.slsmart.shared.validation;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class CnpjValidatorTest {

    @ParameterizedTest
    @ValueSource(strings = {"11222333000181", "11.222.333/0001-81", "12ABC34501DE35", "12.abc.345/01de-35"})
    void acceptsValidNumericAndAlphanumericCnpj(String value) {
        assertThat(CnpjValidator.isValid(value)).isTrue();
    }

    @ParameterizedTest
    @ValueSource(strings = {"11222333000182", "11111111111111", "1122233300018", "12ABC34501DE3A", "", "abc"})
    void rejectsInvalidCnpj(String value) {
        assertThat(CnpjValidator.isValid(value)).isFalse();
    }

    @Test
    void normalizeRemovesMaskAndUppercases() {
        assertThat(CnpjValidator.normalize(" 12.abc.345/01de-35 ")).isEqualTo("12ABC34501DE35");
        assertThat(CnpjValidator.normalize(null)).isNull();
    }

    @Test
    void nullIsLeftToNotBlankValidation() {
        assertThat(new CnpjValidator().isValid(null, null)).isTrue();
        assertThat(CnpjValidator.isValid(null)).isFalse();
    }
}
