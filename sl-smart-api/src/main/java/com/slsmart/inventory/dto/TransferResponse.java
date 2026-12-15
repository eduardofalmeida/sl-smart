package com.slsmart.inventory.dto;

import com.slsmart.inventory.domain.TransferStatus;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

public record TransferResponse(
        UUID id,
        String number,
        UUID originStoreId,
        String originStoreName,
        UUID destinationStoreId,
        String destinationStoreName,
        TransferStatus status,
        String notes,
        List<Item> items,
        Instant createdAt,
        Instant updatedAt,
        Long version) {

    public record Item(UUID id, UUID variantId, String displayName, BigDecimal quantity, UUID lotId) {
    }
}
