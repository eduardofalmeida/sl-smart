package com.slsmart.shared.security;

import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import org.springframework.security.oauth2.jwt.Jwt;

/** Identidade e autorizações extraídas de um access token já validado. */
public record AuthenticatedPrincipal(
        UUID subjectId,
        PrincipalType type,
        UUID tenantId,
        Set<String> roles,
        Set<String> permissions,
        Set<UUID> storeIds,
        boolean passwordChangeRequired) {

    public AuthenticatedPrincipal {
        roles = Set.copyOf(roles);
        permissions = Set.copyOf(permissions);
        storeIds = Set.copyOf(storeIds);
    }

    public static AuthenticatedPrincipal from(Jwt jwt) {
        PrincipalType type = PrincipalType.valueOf(jwt.getClaimAsString(TokenClaims.PRINCIPAL_TYPE));
        String tenant = jwt.getClaimAsString(TokenClaims.TENANT_ID);
        if (type == PrincipalType.USER && tenant == null) {
            throw new IllegalArgumentException("Token de usuário sem tenant.");
        }
        Boolean pwdChange = jwt.getClaimAsBoolean(TokenClaims.PASSWORD_CHANGE_REQUIRED);
        return new AuthenticatedPrincipal(
                UUID.fromString(jwt.getSubject()),
                type,
                type == PrincipalType.USER ? UUID.fromString(tenant) : null,
                stringSet(jwt, TokenClaims.ROLES),
                stringSet(jwt, TokenClaims.PERMISSIONS),
                stringSet(jwt, TokenClaims.STORE_IDS).stream().map(UUID::fromString).collect(Collectors.toSet()),
                Boolean.TRUE.equals(pwdChange));
    }

    public boolean isPlatformAdmin() {
        return type == PrincipalType.PLATFORM_ADMIN;
    }

    public boolean hasRole(String role) {
        return roles.contains(role);
    }

    public boolean hasPermission(String permission) {
        return permissions.contains(permission);
    }

    private static Set<String> stringSet(Jwt jwt, String claim) {
        List<String> values = jwt.getClaimAsStringList(claim);
        return values == null ? Set.of() : Set.copyOf(values);
    }
}
