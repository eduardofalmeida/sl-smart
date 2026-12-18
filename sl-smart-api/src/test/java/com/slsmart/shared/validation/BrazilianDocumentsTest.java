package com.slsmart.shared.validation;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;

class BrazilianDocumentsTest {

    @Test
    void acceptsCpfWithCorrectCheckDigits() {
        assertThat(BrazilianDocuments.isValidCpf("39053344705")).isTrue();
        assertThat(BrazilianDocuments.isValidCpf("52998224725")).isTrue();
        assertThat(BrazilianDocuments.isValidCpf("10000000019")).isTrue();
    }

    @ParameterizedTest
    @NullSource
    @ValueSource(strings = {"39053344704", "39053344715", "11111111111", "00000000000", "3905334470", "390.533.447-05",
            "3905334470A"})
    void rejectsInvalidCpf(String value) {
        assertThat(BrazilianDocuments.isValidCpf(value)).isFalse();
    }

    @ParameterizedTest
    @ValueSource(strings = {"11988887777", "1133334444", "5511988887777", "+5511988887777", "551133334444"})
    void acceptsBrazilianPhones(String value) {
        assertThat(BrazilianDocuments.isValidPhone(value)).isTrue();
    }

    @ParameterizedTest
    @NullSource
    @ValueSource(strings = {"988887777", "11888877776", "01988887777", "10988887777", "119888877771", "+1415555",
            "11-98888-7777"})
    void rejectsInvalidPhones(String value) {
        assertThat(BrazilianDocuments.isValidPhone(value)).isFalse();
    }
}
