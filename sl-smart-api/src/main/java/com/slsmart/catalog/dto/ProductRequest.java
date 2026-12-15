package com.slsmart.catalog.dto;

import com.slsmart.catalog.domain.MeasureUnit;
import com.slsmart.catalog.domain.ProductType;
import com.slsmart.shared.validation.Money;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

/**
 * Cadastro completo do produto. Na edição, a lista de variações substitui a atual: variações com
 * {@code id} são atualizadas, sem {@code id} são incluídas e as ausentes são removidas.
 */
public record ProductRequest(
        @NotNull UUID categoryId,
        @NotBlank @Size(max = 120) String name,
        @Size(max = 1000) String description,
        @Schema(description = "Somente no cadastro; não pode ser alterado.") ProductType type,
        @NotNull MeasureUnit unit,
        @Schema(description = "Falso para insumos (usados em receitas, não vendidos).") Boolean sellable,
        Boolean trackStock,
        @DecimalMin("0") @Digits(integer = 11, fraction = 3) BigDecimal minStock,
        Boolean ageRestricted,
        Boolean sendToKitchen,
        @Pattern(regexp = "^$|^[0-9]{4}\\.?[0-9]{2}\\.?[0-9]{2}$", message = "NCM deve ter 8 dígitos.") String ncm,
        @Pattern(regexp = "^$|^[0-9]{2}\\.?[0-9]{3}\\.?[0-9]{2}$", message = "CEST deve ter 7 dígitos.") String cest,
        @Pattern(regexp = "^$|^[1-7]\\.?[0-9]{3}$", message = "CFOP inválido.") String cfop,
        @Size(max = 10) List<@NotBlank @Size(max = 30) String> tags,
        @NotEmpty @Size(max = 50) List<@Valid @NotNull Variant> variants,
        @Size(max = 30) List<@Valid @NotNull ComboItem> comboItems,
        @Size(max = 20) List<@NotNull UUID> addonGroupIds,
        @Schema(description = "Obrigatório na edição (controle de concorrência).") Long version) {

    public record Variant(
            @Schema(description = "Identificador da variação existente; vazio para incluir.") UUID id,
            @Size(max = 60) String name,
            @Size(max = 30) @Pattern(regexp = "^$|^[A-Za-z0-9._/-]+$",
                    message = "Use letras, números, ponto, hífen, barra ou sublinhado.") String code,
            @NotNull @Money BigDecimal salePrice,
            @DecimalMin("0") @Digits(integer = 10, fraction = 4) BigDecimal costPrice,
            Boolean active,
            @Size(max = 10) List<@NotBlank String> barcodes,
            @Size(max = 50) List<@Valid @NotNull RecipeItem> recipe) {
    }

    public record RecipeItem(
            @NotNull UUID ingredientVariantId,
            @NotNull @DecimalMin(value = "0", inclusive = false) @Digits(integer = 10, fraction = 4) BigDecimal quantity) {
    }

    public record ComboItem(
            @NotNull UUID variantId,
            @NotNull @DecimalMin(value = "0", inclusive = false) @Digits(integer = 11, fraction = 3) BigDecimal quantity) {
    }
}
