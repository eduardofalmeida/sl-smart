package com.slsmart.experience.dto;

import java.math.BigDecimal;
import java.util.UUID;

public record ReplenishmentItem(
        UUID variantId,
        String productName,
        String variantName,
        BigDecimal quantity,
        BigDecimal minStock,
        BigDecimal suggested,
        @io.swagger.v3.oas.annotations.media.Schema(description = "Fornecedor preferido (D-127); nulo quando não há.")
        UUID supplierId,
        String supplierName,
        String supplierCode,
        BigDecimal lastCost,
        com.slsmart.catalog.domain.MeasureUnit purchaseUnit,
        BigDecimal purchaseFactor,
        Integer leadTimeDays) {
}
