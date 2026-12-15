package com.slsmart.tenant.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;

public record LoyaltySettingsRequest(
        boolean enabled,
        @NotNull @Min(1) @Max(1000) Integer reaisPerPoint,
        @NotNull Long version) {
}
