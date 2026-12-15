package com.slsmart.platform.dto;

import com.slsmart.identity.domain.UserStatus;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

/** Usuário na ficha da empresa. Sem telefone, senha, PIN, desconto nem permissões individuais. */
public record PlatformUserSummary(
        UUID id,
        String fullName,
        String email,
        UserStatus status,
        List<String> roles,
        Instant lastLoginAt) {
}
