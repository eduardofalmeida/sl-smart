package com.slsmart.shared.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.slsmart.shared.config.SlSmartProperties;
import java.time.Duration;
import java.util.Base64;
import javax.crypto.SecretKey;
import org.junit.jupiter.api.Test;

class JwtKeyConfigTest {

    @Test
    void decodesBase64SecretWithMinimumLength() {
        String secret = Base64.getEncoder().encodeToString(new byte[48]);

        SecretKey key = JwtKeyConfig.resolveKey(jwt(secret, false));

        assertThat(key.getAlgorithm()).isEqualTo("HmacSHA256");
        assertThat(key.getEncoded()).hasSize(48);
    }

    @Test
    void rejectsMissingSecretWhenEphemeralIsNotAllowed() {
        assertThatThrownBy(() -> JwtKeyConfig.resolveKey(jwt("  ", false)))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("SLSMART_JWT_SECRET");
    }

    @Test
    void generatesRandomEphemeralKeyOnlyWhenAllowed() {
        SecretKey first = JwtKeyConfig.resolveKey(jwt(null, true));
        SecretKey second = JwtKeyConfig.resolveKey(jwt(null, true));

        assertThat(first.getEncoded()).hasSize(64);
        assertThat(first.getEncoded()).isNotEqualTo(second.getEncoded());
    }

    @Test
    void rejectsShortSecret() {
        String shortSecret = Base64.getEncoder().encodeToString(new byte[16]);

        assertThatThrownBy(() -> JwtKeyConfig.resolveKey(jwt(shortSecret, true)))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("32 bytes");
    }

    @Test
    void rejectsNonBase64Secret() {
        assertThatThrownBy(() -> JwtKeyConfig.resolveKey(jwt("isto não é base64!", false)))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("Base64");
    }

    private static SlSmartProperties.Jwt jwt(String secret, boolean allowEphemeral) {
        return new SlSmartProperties.Jwt(secret, "sl-smart", Duration.ofMinutes(15), allowEphemeral);
    }
}
