package com.slsmart.dining.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/** Remove ({@code waived = true}) ou reativa a taxa de serviço da comanda; o motivo é obrigatório (D-124). */
public record TabServiceFeeRequest(
        @Schema(description = "Verdadeiro remove a taxa; falso reativa.") @NotNull Boolean waived,
        @NotBlank @Size(max = 255) String reason) {
}
