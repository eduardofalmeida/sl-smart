package com.slsmart.reports.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.UUID;

public record ReviewRequest(
        @NotNull UUID saleId,
        @Min(1) @Max(5) int rating,
        @Size(max = 500) String comment) {
}
