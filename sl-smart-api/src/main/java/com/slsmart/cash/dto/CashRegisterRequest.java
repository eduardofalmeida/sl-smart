package com.slsmart.cash.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record CashRegisterRequest(
        @NotBlank @Size(max = 80) String name,
        Long version) {
}
