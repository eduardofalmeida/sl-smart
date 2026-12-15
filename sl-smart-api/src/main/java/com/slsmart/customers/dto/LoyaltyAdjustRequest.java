package com.slsmart.customers.dto;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record LoyaltyAdjustRequest(
        @NotNull Integer points,
        @Size(max = 255) String notes) {
}
