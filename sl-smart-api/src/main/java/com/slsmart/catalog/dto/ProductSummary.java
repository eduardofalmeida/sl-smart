package com.slsmart.catalog.dto;

import com.slsmart.catalog.domain.MeasureUnit;
import com.slsmart.catalog.domain.ProductType;
import io.swagger.v3.oas.annotations.media.Schema;
import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

/** Linha da listagem de produtos. Faixa de preço base considerando as variações ativas. */
public record ProductSummary(
        UUID id,
        String name,
        UUID categoryId,
        String categoryName,
        ProductType type,
        MeasureUnit unit,
        boolean sellable,
        boolean active,
        int variantCount,
        BigDecimal minPrice,
        BigDecimal maxPrice,
        List<String> codes,
        List<String> tags,
        String thumbnailUrl,
        @Schema(description = "Alguma variação tem ficha técnica (D-126).") boolean hasRecipe,
        Long version) {
}
