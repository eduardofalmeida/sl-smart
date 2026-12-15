package com.slsmart.catalog.dto;

import com.slsmart.shared.validation.Money;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

public record AddonGroupRequest(
        @NotBlank @Size(max = 80) String name,
        @Size(max = 255) String description,
        @NotNull @Min(0) @Max(50) Integer minSelect,
        @NotNull @Min(1) @Max(50) Integer maxSelect,
        @NotEmpty @Size(max = 50) List<@Valid @NotNull Option> options,
        @Schema(description = "Obrigatório na edição (controle de concorrência).") Long version) {

    public record Option(
            @Schema(description = "Identificador da opção existente; vazio para incluir.") UUID id,
            @NotBlank @Size(max = 80) String name,
            @NotNull @Money BigDecimal price,
            Boolean active) {
    }
}
