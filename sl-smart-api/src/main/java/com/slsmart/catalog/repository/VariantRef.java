package com.slsmart.catalog.repository;

import com.slsmart.catalog.domain.MeasureUnit;
import com.slsmart.catalog.domain.ProductType;
import java.math.BigDecimal;
import java.util.UUID;

/** Dados resumidos de uma variação, usados em referências (receitas, combos, promoções e seletores). */
public record VariantRef(
        UUID variantId,
        UUID productId,
        String productName,
        String variantName,
        String code,
        MeasureUnit unit,
        ProductType productType,
        boolean sellable,
        boolean trackStock,
        boolean productActive,
        boolean variantActive,
        BigDecimal salePrice,
        BigDecimal costPrice) {

    public String displayName() {
        return variantName == null ? productName : productName + " — " + variantName;
    }

    public boolean usable() {
        return productActive && variantActive;
    }
}
