package com.slsmart.inventory.dto;

import com.slsmart.catalog.domain.MeasureUnit;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

public record BalanceResponse(
        UUID variantId,
        UUID productId,
        String productName,
        String variantName,
        String displayName,
        String code,
        MeasureUnit unit,
        BigDecimal quantity,
        BigDecimal reservedQuantity,
        BigDecimal available,
        BigDecimal avgCost,
        BigDecimal minStock,
        boolean lowStock,
        Instant updatedAt,
        List<LotResponse> lots) {
}
