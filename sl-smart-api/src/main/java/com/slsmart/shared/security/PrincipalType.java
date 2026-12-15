package com.slsmart.shared.security;

public enum PrincipalType {
    /** Usuário de uma empresa (tenant). */
    USER,
    /** Administrador da plataforma SaaS, fora de qualquer tenant. */
    PLATFORM_ADMIN
}
