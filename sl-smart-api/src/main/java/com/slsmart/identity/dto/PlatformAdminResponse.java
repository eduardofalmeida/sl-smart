package com.slsmart.identity.dto;

import java.time.Instant;
import java.util.UUID;

/** Administrador da plataforma. Sem hash, tentativas de login nem token. */
public record PlatformAdminResponse(
        UUID id,
        String fullName,
        String email,
        boolean active,
        boolean mustChangePassword,
        boolean locked,
        Instant lastLoginAt,
        Instant createdAt) {
}
