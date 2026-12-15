package com.slsmart.identity.dto;

import com.slsmart.shared.security.PrincipalType;
import com.slsmart.tenant.dto.StoreSummary;
import com.slsmart.tenant.dto.TenantSummary;
import java.util.List;
import java.util.UUID;

/** Perfil e autorizações atuais (lidos do banco, não do token). */
public record MeResponse(
        UUID id,
        PrincipalType type,
        String fullName,
        String email,
        TenantSummary tenant,
        List<String> roles,
        List<String> permissions,
        List<StoreSummary> stores,
        boolean passwordChangeRequired) {
}
