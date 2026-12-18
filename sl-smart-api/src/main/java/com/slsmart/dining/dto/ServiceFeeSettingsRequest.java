package com.slsmart.dining.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotNull;
import java.math.BigDecimal;

/** Taxa de serviço da loja ativa (D-124). Vale para comandas abertas depois da alteração. */
public record ServiceFeeSettingsRequest(
        @NotNull Boolean enabled,
        @Schema(description = "Percentual de 0 a 30.") @NotNull @DecimalMin("0") @DecimalMax("30")
        @Digits(integer = 2, fraction = 2) BigDecimal percent) {
}
