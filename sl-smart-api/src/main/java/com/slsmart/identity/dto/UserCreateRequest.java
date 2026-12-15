package com.slsmart.identity.dto;

import com.slsmart.identity.domain.PermissionEffect;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

public record UserCreateRequest(
        @NotBlank @Size(max = 120) String fullName,
        @NotBlank @Email @Size(max = 254) String email,
        @Pattern(regexp = "^$|^\\+?[0-9 ()-]{8,20}$", message = "Telefone inválido.") String phone,
        @Schema(description = "Senha provisória; o usuário deverá trocá-la no primeiro acesso.")
        @NotBlank @Size(max = 128) String password,
        @NotEmpty Set<@NotBlank String> roles,
        @Schema(description = "Lojas acessíveis. Ignorado para proprietários (acesso a todas).")
        @NotNull Set<@NotNull UUID> storeIds,
        @Schema(description = "Ajustes individuais sobre as permissões dos papéis (GRANT/REVOKE).")
        Map<@NotBlank String, @NotNull PermissionEffect> permissionOverrides,
        @DecimalMin("0") @DecimalMax("100") @Digits(integer = 3, fraction = 2) BigDecimal maxDiscountPercent,
        @Schema(description = "PIN de 4 a 6 dígitos para desconto, sangria e cancelamento.")
        @Pattern(regexp = "^$|^\\d{4,6}$", message = "PIN deve ter 4 a 6 dígitos.") String operationPin) {

    @Override
    public String toString() {
        return "UserCreateRequest[email=" + email + ", roles=" + roles + ", password=***, operationPin=***]";
    }
}
