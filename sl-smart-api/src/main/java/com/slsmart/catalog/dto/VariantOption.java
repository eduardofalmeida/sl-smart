package com.slsmart.catalog.dto;

import com.slsmart.catalog.domain.MeasureUnit;
import com.slsmart.catalog.domain.ProductType;
import java.math.BigDecimal;
import java.util.UUID;

/** Opção do seletor de produtos/variações. */
public record VariantOption(
        UUID variantId,
        UUID productId,
        String productName,
        String variantName,
        String displayName,
        String code,
        MeasureUnit unit,
        ProductType productType,
        boolean sellable,
        boolean active,
        BigDecimal salePrice,
        BigDecimal costPrice) {
}
