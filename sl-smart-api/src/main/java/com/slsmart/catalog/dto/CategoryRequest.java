package com.slsmart.catalog.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.util.UUID;

public record CategoryRequest(
        @NotBlank @Size(max = 80) String name,
        @Schema(description = "Categoria pai (somente categorias raiz podem ter subcategorias).") UUID parentId,
        @Size(max = 255) String description,
        @Min(0) @Max(9999) Integer sortOrder,
        @Schema(description = "Código da estação do KDS (ex.: BAR). Vazio usa a estação padrão da loja.")
        @Size(max = 20) String kitchenStationCode,
        @Schema(description = "Itens da categoria não pagam taxa de serviço (D-124).") Boolean serviceFeeExempt,
        @Schema(description = "Obrigatório na edição (controle de concorrência).") Long version) {
}
