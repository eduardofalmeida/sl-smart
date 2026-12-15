package com.slsmart.tenant.dto;

import com.slsmart.shared.dto.AddressDto;
import com.slsmart.shared.validation.ValidTimeZone;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/** O CNPJ não é alterável após o cadastro. */
public record CompanyUpdateRequest(
        @NotBlank @Size(max = 160) String legalName,
        @NotBlank @Size(max = 120) String tradeName,
        @Email @Size(max = 254) String email,
        @Pattern(regexp = "^$|^\\+?[0-9 ()-]{8,20}$", message = "Telefone inválido.") String phone,
        @Valid AddressDto address,
        @NotBlank @ValidTimeZone String timezone,
        @NotNull Long version) {
}
