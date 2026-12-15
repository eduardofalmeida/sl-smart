package com.slsmart.identity.domain;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;
import java.time.Instant;
import org.junit.jupiter.api.Test;

class LoginCredentialsTest {

    private static final Instant NOW = Instant.parse("2026-10-30T12:00:00Z");
    private static final Duration LOCK = Duration.ofMinutes(15);

    @Test
    void locksAfterMaxFailuresUntilLockExpires() {
        LoginCredentials credentials = new LoginCredentials("hash", false, NOW);

        for (int i = 0; i < 4; i++) {
            assertThat(credentials.registerFailure(NOW, 5, LOCK)).isFalse();
        }
        assertThat(credentials.registerFailure(NOW, 5, LOCK)).isTrue();

        assertThat(credentials.isLocked(NOW.plus(Duration.ofMinutes(14)))).isTrue();
        assertThat(credentials.isLocked(NOW.plus(LOCK))).isFalse();
        assertThat(credentials.getFailedLoginAttempts()).as("contador reinicia após bloquear").isZero();
    }

    @Test
    void successResetsFailuresAndRecordsLastLogin() {
        LoginCredentials credentials = new LoginCredentials("hash", false, NOW);
        credentials.registerFailure(NOW, 5, LOCK);

        credentials.registerSuccess(NOW.plusSeconds(10));

        assertThat(credentials.getFailedLoginAttempts()).isZero();
        assertThat(credentials.getLastLoginAt()).isEqualTo(NOW.plusSeconds(10));
    }

    @Test
    void changingPasswordUnlocksAndUpdatesFlags() {
        LoginCredentials credentials = new LoginCredentials("hash", true, NOW);
        for (int i = 0; i < 5; i++) {
            credentials.registerFailure(NOW, 5, LOCK);
        }

        credentials.changePassword("novo", false, NOW.plusSeconds(60));

        assertThat(credentials.isLocked(NOW.plusSeconds(61))).isFalse();
        assertThat(credentials.isMustChangePassword()).isFalse();
        assertThat(credentials.getPasswordHash()).isEqualTo("novo");
        assertThat(credentials.getPasswordChangedAt()).isEqualTo(NOW.plusSeconds(60));
    }
}
