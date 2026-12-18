package com.slsmart.inventory.dto;

import com.slsmart.catalog.domain.MeasureUnit;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

/** {@code lastCost}: custo de uma unidade de estoque no último recebimento deste fornecedor. */
public record VariantSupplierResponse(
        UUID id,
        UUID variantId,
        UUID supplierId,
        String supplierName,
        boolean preferred,
        String supplierCode,
        BigDecimal lastCost,
        Instant lastReceivedAt,
        MeasureUnit purchaseUnit,
        BigDecimal purchaseFactor,
        Integer leadTimeDays) {
}
