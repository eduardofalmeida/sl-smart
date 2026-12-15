package com.slsmart.fiscal.dto;

import com.slsmart.fiscal.domain.FiscalKind;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;

public record FiscalUnusedRequest(
        @NotNull FiscalKind kind,
        @Min(1) @Max(999_999_999) int number,
        @Min(1) @Max(999) int series) {
}
