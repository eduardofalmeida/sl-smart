package com.slsmart.identity.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/** Proprietário inicial de uma empresa (cadastro pela plataforma). A senha é provisória. */
public record OwnerRequest(
        @NotBlank @Size(max = 120) String fullName,
        @NotBlank @Email @Size(max = 254) String email,
        @Pattern(regexp = "^$|^\\+?[0-9 ()-]{8,20}$", message = "Telefone inválido.") String phone,
        @NotBlank @Size(max = 128) String password) {

    @Override
    public String toString() {
        return "OwnerRequest[email=" + email + ", password=***]";
    }
}
