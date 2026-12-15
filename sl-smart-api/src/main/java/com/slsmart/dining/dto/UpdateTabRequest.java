package com.slsmart.dining.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record UpdateTabRequest(
        @Min(1) @Max(99) Integer covers,
        @Size(max = 120) String guestName,
        @Size(max = 255) String notes,
        @Pattern(regexp = "^$|^[0-9A-Za-z./-]{11,20}$", message = "Informe um CPF ou CNPJ válido.")
        String customerDocument) {
}
