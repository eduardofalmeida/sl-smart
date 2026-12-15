package com.slsmart.catalog.dto;

import com.slsmart.catalog.domain.MeasureUnit;
import com.slsmart.catalog.domain.ProductType;
import io.swagger.v3.oas.annotations.media.Schema;
import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

/** Item vendável na loja com o preço vigente no momento da consulta. */
public record StoreItem(
        UUID variantId,
        UUID productId,
        String productName,
        String variantName,
        String displayName,
        String code,
        List<String> barcodes,
        UUID categoryId,
        String categoryName,
        ProductType type,
        MeasureUnit unit,
        boolean ageRestricted,
        boolean sendToKitchen,
        @Schema(description = "Preço base do catálogo.") BigDecimal basePrice,
        @Schema(description = "Preço da loja (próprio ou base), antes das promoções.") BigDecimal storePrice,
        @Schema(description = "Preço vigente (com a melhor promoção válida).") BigDecimal price,
        Promotion promotion,
        String thumbnailUrl) {

    public record Promotion(UUID id, String name) {
    }
}
