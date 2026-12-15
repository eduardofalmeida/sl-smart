package com.slsmart.billing.dto;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;

public record RecordPaymentRequest(
        @NotNull @DecimalMin("0.00") BigDecimal amount,
        boolean paid,
        @Size(max = 80) String reference) {
}
