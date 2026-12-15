package com.slsmart.delivery.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record CourierRequest(
        @NotBlank @Size(max = 120) String name,
        @Size(max = 20) String phone,
        boolean active,
        Long version) {
}
