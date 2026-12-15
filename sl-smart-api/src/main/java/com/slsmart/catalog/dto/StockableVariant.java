package com.slsmart.catalog.dto;

import com.slsmart.catalog.domain.MeasureUnit;
import java.math.BigDecimal;
import java.util.UUID;

/** Variação visível ao estoque (produto com controle de saldo). */
public record StockableVariant(
        UUID variantId,
        UUID productId,
        String productName,
        String variantName,
        String code,
        MeasureUnit unit,
        boolean trackStock,
        BigDecimal minStock,
        BigDecimal costPrice,
        boolean productActive,
        boolean variantActive) {

    public String displayName() {
        return variantName == null || variantName.isBlank() ? productName : productName + " — " + variantName;
    }
}
