package com.slsmart.cash.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record ReopenSessionRequest(
        @NotBlank @Size(max = 255) String reason) {
}
