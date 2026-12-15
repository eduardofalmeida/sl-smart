package com.slsmart.shared.security;

/**
 * Nomes das claims do access token. Emissor (módulo de autenticação) e consumidor
 * (resource server) devem usar exclusivamente estas constantes.
 * O token não carrega dados pessoais: apenas identificadores e autorizações.
 */
public final class TokenClaims {

    public static final String TENANT_ID = "tenantId";
    public static final String ROLES = "roles";
    public static final String PERMISSIONS = "permissions";
    public static final String STORE_IDS = "storeIds";
    public static final String PRINCIPAL_TYPE = "principalType";
    public static final String PASSWORD_CHANGE_REQUIRED = "pwdChange";

    public static final String ROLE_AUTHORITY_PREFIX = "ROLE_";
    public static final String PLATFORM_ADMIN_ROLE = "PLATFORM_ADMIN";

    private TokenClaims() {
    }
}
