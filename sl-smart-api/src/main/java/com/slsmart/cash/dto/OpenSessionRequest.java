package com.slsmart.cash.dto;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotNull;
import java.math.BigDecimal;
import java.util.UUID;

public record OpenSessionRequest(
        @NotNull UUID registerId,
        @NotNull @DecimalMin("0") @Digits(integer = 12, fraction = 2) BigDecimal openingFund) {
}
