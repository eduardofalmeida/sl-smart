package com.slsmart.delivery.dto;

import com.slsmart.delivery.domain.CouponKind;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.time.Instant;

public record CouponRequest(
        @NotBlank @Size(max = 40) String code,
        @NotNull CouponKind kind,
        @NotNull @DecimalMin("0.01") @Digits(integer = 12, fraction = 2) BigDecimal amount,
        @DecimalMin("0") @Digits(integer = 12, fraction = 2) BigDecimal minOrder,
        boolean active,
        Instant startsAt,
        Instant endsAt,
        Long version) {
}
