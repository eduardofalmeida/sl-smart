package com.slsmart.identity.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.slsmart.shared.exception.ApiException;
import com.slsmart.shared.exception.ErrorCode;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class PasswordPolicyTest {

    private final PasswordPolicy policy = new PasswordPolicy();

    @Test
    void acceptsLongPasswordWithLettersAndDigits() {
        assertThatCode(() -> policy.validate("Adega2026segura", "maria@adega.test", "password"))
                .doesNotThrowAnyException();
    }

    @ParameterizedTest
    @ValueSource(strings = {"curta1", "somenteletrasaqui", "1234567890123", "aaaa1111aaaa"})
    void rejectsShortOrPredictablePasswords(String password) {
        assertThat(PasswordPolicy.check(password, "x@y.test")).isNotNull();
    }

    @Test
    void rejectsNullAndTooLongPasswords() {
        assertThat(PasswordPolicy.check(null, "x@y.test")).isNotNull();
        assertThat(PasswordPolicy.check("a1".repeat(65), "x@y.test")).isNotNull();
    }

    @Test
    void rejectsPasswordContainingEmailName() {
        assertThat(PasswordPolicy.check("Mariana2026!", "mariana@adega.test")).contains("e-mail");
        assertThat(PasswordPolicy.check("Ana2026segura", "ana@adega.test"))
                .as("nomes curtos não são considerados").isNull();
    }

    @Test
    void validationErrorPointsToTheField() {
        assertThatThrownBy(() -> policy.validate("fraca", "x@y.test", "newPassword"))
                .isInstanceOfSatisfying(ApiException.class, ex -> {
                    assertThat(ex.getErrorCode()).isEqualTo(ErrorCode.VALIDATION_ERROR);
                    assertThat(ex.getDetails()).singleElement()
                            .satisfies(detail -> assertThat(detail.field()).isEqualTo("newPassword"));
                });
    }
}
