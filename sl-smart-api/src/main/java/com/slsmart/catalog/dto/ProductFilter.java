package com.slsmart.catalog.dto;

import com.slsmart.catalog.domain.ProductType;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Size;
import java.util.UUID;

public record ProductFilter(
        @Schema(description = "Nome, código interno ou código de barras.") @Size(max = 120) String search,
        @Schema(description = "Inclui as subcategorias.") UUID categoryId,
        ProductType type,
        Boolean sellable,
        Boolean active,
        @Size(max = 30) String tag) {
}
