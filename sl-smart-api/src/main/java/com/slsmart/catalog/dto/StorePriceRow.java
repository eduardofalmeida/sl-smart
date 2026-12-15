package com.slsmart.catalog.dto;

import com.slsmart.catalog.domain.MeasureUnit;
import com.slsmart.catalog.domain.ProductType;
import io.swagger.v3.oas.annotations.media.Schema;
import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

/** Produto com preços e disponibilidade na loja selecionada. */
public record StorePriceRow(
        UUID productId,
        String productName,
        String categoryName,
        ProductType type,
        MeasureUnit unit,
        boolean active,
        @Schema(description = "Falso quando o produto foi desabilitado nesta loja.") boolean available,
        List<Variant> variants) {

    public record Variant(
            UUID variantId,
            String name,
            String code,
            boolean active,
            BigDecimal basePrice,
            @Schema(description = "Preço próprio da loja; vazio quando vale o preço base.") BigDecimal storePrice) {
    }
}
