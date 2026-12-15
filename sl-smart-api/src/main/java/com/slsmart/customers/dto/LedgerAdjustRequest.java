package com.slsmart.customers.dto;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;

public record LedgerAdjustRequest(
        @NotNull BigDecimal amount,
        @Size(max = 255) String notes) {
}
