package com.slsmart.tenant.controller;

import com.slsmart.tenant.dto.CompanyResponse;
import com.slsmart.tenant.dto.CompanyUpdateRequest;
import com.slsmart.tenant.dto.LoyaltySettingsRequest;
import com.slsmart.tenant.dto.LoyaltySettingsResponse;
import com.slsmart.tenant.dto.WebhookSecretsResponse;
import com.slsmart.tenant.service.TenantService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/company")
@Tag(name = "Empresa", description = "Dados cadastrais da empresa do usuário autenticado")
@PreAuthorize("hasAuthority('SETTINGS_MANAGE')")
public class CompanyController {

    private final TenantService tenantService;

    public CompanyController(TenantService tenantService) {
        this.tenantService = tenantService;
    }

    @GetMapping
    @Operation(summary = "Consultar dados da empresa")
    public CompanyResponse get() {
        return tenantService.getCurrentCompany();
    }

    @PutMapping
    @Operation(summary = "Atualizar dados da empresa", description = "O CNPJ não é alterável. Exige a versão atual.")
    public CompanyResponse update(@Valid @RequestBody CompanyUpdateRequest request) {
        return tenantService.updateCurrentCompany(request);
    }

    @GetMapping("/loyalty")
    @Operation(summary = "Programa de pontos da empresa")
    public LoyaltySettingsResponse loyalty() {
        return tenantService.currentLoyalty();
    }

    @PutMapping("/loyalty")
    @Operation(summary = "Ligar, desligar ou alterar o valor de cada ponto")
    public LoyaltySettingsResponse updateLoyalty(@Valid @RequestBody LoyaltySettingsRequest request) {
        return tenantService.updateLoyalty(request);
    }

    @GetMapping("/webhook-secrets")
    @Operation(summary = "Segredos de webhook da empresa")
    public WebhookSecretsResponse webhookSecrets() {
        return tenantService.currentWebhookSecrets();
    }
}
