package com.slsmart.platform.controller;

import com.slsmart.audit.dto.PlatformAuditEntry;
import com.slsmart.platform.dto.PlatformStoreSummary;
import com.slsmart.platform.dto.PlatformUsageResponse;
import com.slsmart.platform.dto.PlatformUserSummary;
import com.slsmart.platform.dto.TenantOnboardingRequest;
import com.slsmart.platform.dto.TenantOnboardingResponse;
import com.slsmart.platform.service.PlatformDirectoryService;
import com.slsmart.platform.service.PlatformTenantService;
import com.slsmart.shared.web.PageResponse;
import com.slsmart.tenant.dto.CompanyResponse;
import com.slsmart.tenant.dto.CompanyUpdateRequest;
import com.slsmart.tenant.dto.WebhookSecretsResponse;
import com.slsmart.tenant.service.TenantService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Size;
import java.net.URI;
import java.util.List;
import java.util.UUID;
import org.springdoc.core.annotations.ParameterObject;
import org.springframework.data.domain.Pageable;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@Validated
@RestController
@RequestMapping("/api/v1/platform/tenants")
@Tag(name = "Plataforma — Empresas", description = "Administração de empresas (exclusivo do administrador da plataforma)")
@PreAuthorize("hasRole('PLATFORM_ADMIN')")
public class PlatformTenantController {

    private final PlatformTenantService service;
    private final PlatformDirectoryService directory;
    private final TenantService tenants;

    public PlatformTenantController(PlatformTenantService service, PlatformDirectoryService directory,
                                    TenantService tenants) {
        this.service = service;
        this.directory = directory;
        this.tenants = tenants;
    }

    @GetMapping
    @Operation(summary = "Listar empresas", description = "Busca por nome fantasia, razão social ou CNPJ.")
    public PageResponse<CompanyResponse> search(@RequestParam(required = false) @Size(max = 120) String search,
                                                @ParameterObject Pageable pageable) {
        return service.search(search, pageable);
    }

    @GetMapping("/{id}")
    @Operation(summary = "Consultar empresa")
    public CompanyResponse get(@PathVariable UUID id) {
        return service.get(id);
    }

    @PutMapping("/{id}")
    @Operation(summary = "Atualizar cadastro da empresa",
            description = "Mesmos campos da empresa. O CNPJ não muda e a situação continua no fluxo da assinatura.")
    public CompanyResponse update(@PathVariable UUID id, @Valid @RequestBody CompanyUpdateRequest request) {
        return directory.update(id, request);
    }

    @GetMapping("/{id}/stores")
    @Operation(summary = "Lojas da empresa", description = "Nome, tipo e situação. Sem documento, contato ou endereço.")
    public List<PlatformStoreSummary> stores(@PathVariable UUID id) {
        return directory.stores(id);
    }

    @GetMapping("/{id}/users")
    @Operation(summary = "Usuários da empresa",
            description = "Nome, e-mail de acesso, papéis, situação e último acesso. Sem telefone, senha, PIN ou permissão individual.")
    public List<PlatformUserSummary> users(@PathVariable UUID id) {
        return directory.users(id);
    }

    @GetMapping("/{id}/usage")
    @Operation(summary = "Uso contra o teto do plano")
    public PlatformUsageResponse usage(@PathVariable UUID id) {
        return directory.usage(id);
    }

    @GetMapping("/{id}/history")
    @Operation(summary = "Histórico administrativo da empresa",
            description = "Cadastro, loja, usuário e assinatura desta empresa. Sem venda, cliente, estoque, cozinha, JSON bruto ou IP.")
    public PageResponse<PlatformAuditEntry> history(@PathVariable UUID id, @ParameterObject Pageable pageable) {
        return directory.history(id, pageable);
    }

    @GetMapping("/{id}/webhook-secrets")
    @Operation(summary = "Segredos de webhook da empresa")
    public WebhookSecretsResponse webhookSecrets(@PathVariable UUID id) {
        return tenants.webhookSecrets(id);
    }

    @PostMapping
    @Operation(summary = "Cadastrar empresa", description = "Cria a empresa, a primeira loja e o proprietário "
            + "(senha provisória, troca obrigatória no primeiro acesso) de forma atômica.")
    public ResponseEntity<TenantOnboardingResponse> onboard(@Valid @RequestBody TenantOnboardingRequest request) {
        TenantOnboardingResponse created = service.onboard(request);
        return ResponseEntity.created(URI.create("/api/v1/platform/tenants/" + created.company().id()))
                .body(created);
    }
}
