package com.slsmart.inventory.dto;

import com.slsmart.inventory.domain.MovementDirection;
import com.slsmart.inventory.domain.StockReason;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

public record MovementResponse(
        UUID id,
        UUID storeId,
        UUID variantId,
        String displayName,
        MovementDirection direction,
        StockReason reason,
        BigDecimal quantity,
        BigDecimal unitCost,
        BigDecimal balanceAfter,
        BigDecimal avgCostAfter,
        UUID lotId,
        String lotCode,
        LocalDate expiryDate,
        String referenceType,
        UUID referenceId,
        String notes,
        Instant createdAt) {
}
