package com.slsmart.delivery.dto;

import com.slsmart.sales.domain.PaymentKind;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotNull;
import java.math.BigDecimal;

public record PublicCheckoutPayment(
        @NotNull PaymentKind kind,
        @NotNull @DecimalMin(value = "0.01") @Digits(integer = 12, fraction = 2) BigDecimal amount) {
}
