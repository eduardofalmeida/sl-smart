package com.slsmart.fiscal.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record FiscalCancelRequest(@NotBlank @Size(max = 255) String reason) {
}
