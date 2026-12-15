package com.slsmart.delivery.dto;

import com.slsmart.delivery.domain.StockDeductOn;
import com.slsmart.delivery.domain.StorefrontTheme;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import java.math.BigDecimal;

public record DeliverySettingsRequest(
        boolean deliveryEnabled,
        boolean pickupEnabled,
        @NotNull @DecimalMin("0") @Digits(integer = 12, fraction = 2) BigDecimal minOrderAmount,
        @Min(0) int prepMinutes,
        @NotNull @DecimalMin("0") @Digits(integer = 12, fraction = 2) BigDecimal serviceFee,
        @NotNull StockDeductOn stockDeductOn,
        boolean requireAdult,
        @NotNull StorefrontTheme storefrontTheme,
        @NotNull Long version) {
}
