package com.slsmart.inventory.dto;

import com.slsmart.inventory.domain.CountStatus;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

public record CountResponse(
        UUID id,
        String number,
        UUID storeId,
        CountStatus status,
        String notes,
        Instant countedAt,
        List<Item> items,
        Instant createdAt,
        Instant updatedAt,
        Long version) {

    public record Item(UUID id, UUID variantId, String displayName, BigDecimal expectedQuantity,
                       BigDecimal countedQuantity) {
    }
}
