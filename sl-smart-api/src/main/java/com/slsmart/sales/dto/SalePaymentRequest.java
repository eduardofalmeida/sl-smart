package com.slsmart.sales.dto;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotNull;
import java.math.BigDecimal;
import java.util.UUID;

public record SalePaymentRequest(
        @NotNull UUID paymentMethodId,
        @NotNull @DecimalMin(value = "0.01") @Digits(integer = 12, fraction = 2) BigDecimal amount,
        @DecimalMin("0") @Digits(integer = 12, fraction = 2) BigDecimal receivedAmount) {
}
