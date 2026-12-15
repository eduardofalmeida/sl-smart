package com.slsmart.sales.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record CancelSaleRequest(
        @NotBlank @Size(max = 255) String reason,
        @Pattern(regexp = "^$|^\\d{4,6}$", message = "PIN deve ter 4 a 6 dígitos.") String pin) {
}
