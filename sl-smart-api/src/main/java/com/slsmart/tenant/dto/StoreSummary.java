package com.slsmart.tenant.dto;

import com.slsmart.tenant.domain.StoreType;
import java.util.UUID;

/** Resumo da loja no perfil e em listas. {@code logoUrl} é a miniatura pública, quando houver. */
public record StoreSummary(UUID id, String name, String slug, StoreType type, boolean active, String logoUrl) {

    public StoreSummary(UUID id, String name, String slug, StoreType type, boolean active) {
        this(id, name, slug, type, active, null);
    }
}
