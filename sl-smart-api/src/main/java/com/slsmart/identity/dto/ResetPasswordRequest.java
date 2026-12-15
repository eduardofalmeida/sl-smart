package com.slsmart.identity.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** Senha provisória definida pelo administrador; o usuário deverá trocá-la no próximo acesso. */
public record ResetPasswordRequest(@NotBlank @Size(max = 128) String newPassword) {

    @Override
    public String toString() {
        return "ResetPasswordRequest[***]";
    }
}
