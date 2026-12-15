package com.slsmart.delivery.dto;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;

public record DeliveryZoneRequest(
        @NotBlank @Size(max = 80) String name,
        @DecimalMin("0") @Digits(integer = 12, fraction = 2) BigDecimal fee,
        @DecimalMin("0") @Digits(integer = 12, fraction = 2) BigDecimal minOrderAmount,
        @Min(0) int etaMinutes,
        @NotBlank @Size(max = 255) String postalPrefixes,
        boolean active,
        int sortOrder,
        Long version) {
}
