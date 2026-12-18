package com.slsmart.inventory.dto;

import com.slsmart.catalog.domain.MeasureUnit;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

/** Fornecedores da variação; a lista substitui a atual e mantém o último custo dos que continuam (D-127). */
public record VariantSupplierRequest(@NotNull @Size(max = 10) List<@Valid @NotNull Link> suppliers) {

    public record Link(
            @NotNull UUID supplierId,
            @Schema(description = "Fornecedor preferido para a reposição; no máximo um.") Boolean preferred,
            @Size(max = 60) String supplierCode,
            @Schema(description = "Embalagem em que este fornecedor vende (CX, PCT, DZ). Vai junto com purchaseFactor.")
            MeasureUnit purchaseUnit,
            @DecimalMin(value = "0", inclusive = false) @Digits(integer = 9, fraction = 3) BigDecimal purchaseFactor,
            @Min(0) @Max(365) Integer leadTimeDays) {
    }
}
