package com.slsmart.inventory.service;

import com.slsmart.inventory.domain.StockReason;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.UUID;

/** Pedido de crédito ou débito no ledger. Quantidade sempre positiva; o sentido vem do motivo. */
public record LedgerCommand(
        UUID storeId,
        UUID variantId,
        StockReason reason,
        BigDecimal quantity,
        BigDecimal unitCost,
        String lotCode,
        LocalDate expiryDate,
        UUID lotId,
        String notes,
        String referenceType,
        UUID referenceId) {
}
