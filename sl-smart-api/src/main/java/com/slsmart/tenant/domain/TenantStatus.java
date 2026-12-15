package com.slsmart.tenant.domain;

public enum TenantStatus {
    ACTIVE,
    /** Acesso bloqueado (ex.: inadimplência, Fase 9). Os dados são preservados. */
    SUSPENDED
}
