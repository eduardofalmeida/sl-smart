package com.slsmart.dining.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record DiningTableRequest(
        @NotBlank @Size(max = 40) String name,
        @Min(1) @Max(99) int seats,
        @Min(0) @Max(2000) Integer posX,
        @Min(0) @Max(2000) Integer posY,
        Long version) {
}
