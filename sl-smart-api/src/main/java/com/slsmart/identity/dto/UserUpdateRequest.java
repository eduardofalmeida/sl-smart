package com.slsmart.identity.dto;

import com.slsmart.identity.domain.PermissionEffect;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/** O e-mail (login) não é alterável. */
public record UserUpdateRequest(
        @NotBlank @Size(max = 120) String fullName,
        @Pattern(regexp = "^$|^\\+?[0-9 ()-]{8,20}$", message = "Telefone inválido.") String phone,
        @NotEmpty Set<@NotBlank String> roles,
        @NotNull Set<@NotNull UUID> storeIds,
        Map<@NotBlank String, @NotNull PermissionEffect> permissionOverrides,
        @NotNull Long version,
        @DecimalMin("0") @DecimalMax("100") @Digits(integer = 3, fraction = 2) BigDecimal maxDiscountPercent,
        @Pattern(regexp = "^$|^\\d{4,6}$", message = "PIN deve ter 4 a 6 dígitos.") String operationPin) {
}
