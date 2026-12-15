package com.slsmart.kitchen.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record KitchenStationRequest(
        @NotBlank @Size(max = 80) String name,
        @NotBlank @Size(max = 20) String code,
        @Min(1) @Max(180) int alertAfterMinutes,
        @Min(0) @Max(99) int sortOrder,
        Long version) {
}
