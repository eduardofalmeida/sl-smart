package com.slsmart.platform.dto;

import com.slsmart.identity.dto.OwnerRequest;
import com.slsmart.tenant.dto.CompanyCreateRequest;
import com.slsmart.tenant.dto.StoreRequest;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;

/** Cadastro de uma empresa com sua primeira loja e o proprietário, em uma única operação atômica. */
public record TenantOnboardingRequest(
        @Valid @NotNull CompanyCreateRequest company,
        @Valid @NotNull StoreRequest store,
        @Valid @NotNull OwnerRequest owner) {
}
