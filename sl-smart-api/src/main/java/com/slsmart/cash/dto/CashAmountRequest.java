package com.slsmart.cash.dto;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;

public record CashAmountRequest(
        @NotNull @DecimalMin(value = "0.01") @Digits(integer = 12, fraction = 2) BigDecimal amount,
        @Size(max = 255) String notes,
        @Pattern(regexp = "^$|^\\d{4,6}$", message = "PIN deve ter 4 a 6 dígitos.") String pin) {
}
