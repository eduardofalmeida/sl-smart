package com.slsmart.customers.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;

public record CustomerRequest(
        @NotBlank @Size(max = 120) String name,
        @Pattern(regexp = "^$|^[0-9A-Za-z./-]{11,20}$", message = "Informe um CPF ou CNPJ válido.")
        String document,
        @Email @Size(max = 254) String email,
        @Pattern(regexp = "^$|^\\+?[0-9 ()-]{8,20}$", message = "Telefone inválido.") String phone,
        @Size(max = 255) String notes,
        @DecimalMin("0") @Digits(integer = 12, fraction = 2) BigDecimal creditLimit,
        Boolean marketingConsent,
        @Schema(description = "Obrigatório na edição (controle de concorrência).") Long version) {
}
