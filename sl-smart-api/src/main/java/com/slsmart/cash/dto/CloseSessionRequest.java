package com.slsmart.cash.dto;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotNull;
import java.math.BigDecimal;

public record CloseSessionRequest(
        @NotNull @DecimalMin("0") @Digits(integer = 12, fraction = 2) BigDecimal countedCash) {
}
