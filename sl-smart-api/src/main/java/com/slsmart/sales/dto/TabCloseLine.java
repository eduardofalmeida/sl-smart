package com.slsmart.sales.dto;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

/** Linha de comanda a faturar: preço travado no lançamento (D-042). */
public record TabCloseLine(
        UUID variantId,
        UUID productId,
        String displayName,
        BigDecimal quantity,
        String notes,
        List<UUID> addonIds,
        BigDecimal lockedUnitPrice,
        List<LockedAddon> lockedAddons) {

    public record LockedAddon(UUID addonId, String name, BigDecimal price) {
    }
}
