package com.slsmart.billing.dto;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;

public record PlanRequest(
        @NotBlank @Size(max = 40) String code,
        @NotBlank @Size(max = 80) String name,
        @Size(max = 255) String description,
        @NotNull @DecimalMin("0.00") BigDecimal monthlyPrice,
        @NotNull @DecimalMin("0.00") BigDecimal yearlyPrice,
        @Min(1) int maxStores,
        @Min(1) int maxUsers,
        boolean deliveryEnabled,
        boolean whatsappEnabled,
        boolean financeEnabled,
        boolean advancedReports,
        boolean active) {
}
