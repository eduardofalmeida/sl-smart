package com.slsmart.inventory.dto;

import com.slsmart.shared.dto.AddressDto;
import com.slsmart.shared.validation.Cnpj;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record SupplierRequest(
        @NotBlank @Size(max = 120) String name,
        @Size(max = 120) String tradeName,
        @Cnpj String document,
        @Email @Size(max = 254) String email,
        @Pattern(regexp = "^$|^\\+?[0-9 ()-]{8,20}$", message = "Telefone inválido.") String phone,
        @Size(max = 255) String notes,
        @Valid AddressDto address,
        @Schema(description = "Obrigatório na edição (controle de concorrência).") Long version) {
}
