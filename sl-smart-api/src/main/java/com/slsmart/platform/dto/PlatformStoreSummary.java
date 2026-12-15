package com.slsmart.platform.dto;

import com.slsmart.tenant.domain.StoreType;
import java.time.Instant;
import java.util.UUID;

/** Loja na ficha da empresa. Sem documento, contato, endereço nem logo. */
public record PlatformStoreSummary(UUID id, String name, StoreType type, boolean active, Instant createdAt) {
}
