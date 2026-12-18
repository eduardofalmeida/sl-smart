package com.slsmart.customers.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/** Cadastro rápido feito no balcão ou na comanda: só o necessário para identificar o cliente (D-121). */
public record QuickCustomerRequest(
        @NotBlank @Size(max = 120) String name,
        @NotBlank @Pattern(regexp = "^\\+?[0-9 ()-]{8,20}$", message = "Telefone inválido.") String phone,
        @Pattern(regexp = "^$|^[0-9./-]{11,14}$", message = "Informe um CPF válido.") String document) {
}
