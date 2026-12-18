package com.slsmart.inventory.dto;

import com.slsmart.catalog.domain.MeasureUnit;
import com.slsmart.inventory.domain.PurchaseStatus;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

public record PurchaseOrderResponse(
        UUID id,
        String number,
        UUID storeId,
        UUID supplierId,
        String supplierName,
        PurchaseStatus status,
        LocalDate expectedDate,
        String notes,
        List<Item> items,
        Instant createdAt,
        Instant updatedAt,
        Long version) {

    /** Quantidades e custo na unidade do pedido; {@code purchaseFactor} converte para o estoque (D-126). */
    public record Item(UUID id, UUID variantId, String displayName, BigDecimal quantity, BigDecimal unitCost,
                       BigDecimal receivedQuantity, MeasureUnit purchaseUnit, BigDecimal purchaseFactor) {
    }
}
