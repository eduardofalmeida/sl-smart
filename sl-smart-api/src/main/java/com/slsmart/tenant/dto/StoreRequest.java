package com.slsmart.tenant.dto;

import com.slsmart.shared.dto.AddressDto;
import com.slsmart.shared.validation.Cnpj;
import com.slsmart.shared.validation.ValidTimeZone;
import com.slsmart.tenant.domain.StoreType;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record StoreRequest(
        @NotBlank @Size(max = 120) String name,
        @Schema(description = "Identificador público usado no cardápio (/loja/{slug}). Gerado a partir do nome se vazio.")
        @Size(max = 60) @Pattern(regexp = "^$|^[a-z0-9]+(-[a-z0-9]+)*$",
                message = "Use apenas letras minúsculas, números e hífens.") String slug,
        @NotNull StoreType type,
        @Cnpj String document,
        @Email @Size(max = 254) String email,
        @Pattern(regexp = "^$|^\\+?[0-9 ()-]{8,20}$", message = "Telefone inválido.") String phone,
        @Pattern(regexp = "^$|^\\+?[0-9 ()-]{8,20}$", message = "WhatsApp inválido.") String whatsapp,
        @Valid AddressDto address,
        @ValidTimeZone String timezone,
        @Pattern(regexp = "^$|^#[0-9a-fA-F]{6}$", message = "Cor inválida (use #RRGGBB).") String primaryColor,
        @Schema(description = "Obrigatório na edição (controle de concorrência).") Long version) {
}
