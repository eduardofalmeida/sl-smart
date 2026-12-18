package com.slsmart.catalog.dto;

import com.slsmart.catalog.domain.MeasureUnit;
import com.slsmart.catalog.domain.ProductType;
import io.swagger.v3.oas.annotations.media.Schema;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

public record ProductResponse(
        UUID id,
        UUID categoryId,
        String categoryName,
        String name,
        String description,
        ProductType type,
        MeasureUnit unit,
        boolean sellable,
        boolean trackStock,
        BigDecimal minStock,
        boolean ageRestricted,
        boolean sendToKitchen,
        String kitchenStationCode,
        boolean serviceFeeExempt,
        String ncm,
        String cest,
        String cfop,
        List<String> tags,
        boolean active,
        List<Variant> variants,
        List<ComboItem> comboItems,
        List<AddonGroupRef> addonGroups,
        List<ImageResponse> images,
        Instant createdAt,
        Instant updatedAt,
        Long version) {

    public record Variant(
            UUID id,
            String name,
            String code,
            BigDecimal salePrice,
            BigDecimal costPrice,
            @Schema(description = "Custo calculado pela ficha técnica (quando há receita).") BigDecimal recipeCost,
            @Schema(description = "Margem sobre o preço de venda (%), pelo custo informado ou da receita.")
            BigDecimal marginPercent,
            boolean active,
            List<String> barcodes,
            List<RecipeItem> recipe,
            MeasureUnit purchaseUnit,
            BigDecimal purchaseFactor) {
    }

    /** {@code quantity} na unidade do insumo; {@code inputUnit}/{@code inputQuantity} como o usuário digitou (D-126). */
    public record RecipeItem(UUID ingredientVariantId, String ingredientName, MeasureUnit unit, BigDecimal quantity,
                             BigDecimal unitCost, BigDecimal totalCost, MeasureUnit inputUnit,
                             BigDecimal inputQuantity) {
    }

    public record ComboItem(UUID variantId, String name, MeasureUnit unit, BigDecimal quantity, BigDecimal unitPrice) {
    }

    public record AddonGroupRef(UUID id, String name, boolean active) {
    }
}
