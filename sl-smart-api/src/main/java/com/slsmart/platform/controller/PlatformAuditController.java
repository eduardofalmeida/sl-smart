package com.slsmart.platform.controller;

import com.slsmart.audit.dto.PlatformAuditEntry;
import com.slsmart.audit.service.AuditService;
import com.slsmart.shared.tenant.TenantContext;
import com.slsmart.shared.web.PageResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springdoc.core.annotations.ParameterObject;
import org.springframework.data.domain.Pageable;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/platform/audit-logs")
@Tag(name = "Plataforma — Auditoria", description = "Trilha da administração da plataforma")
@PreAuthorize("hasRole('PLATFORM_ADMIN')")
public class PlatformAuditController {

    private final AuditService audit;

    public PlatformAuditController(AuditService audit) {
        this.audit = audit;
    }

    @GetMapping
    @Operation(summary = "Auditoria da plataforma",
            description = "Ações da plataforma e fatos do administrador da plataforma. "
                    + "Não inclui a trilha operacional das lojas nem o JSON bruto, o IP ou segredos.")
    public PageResponse<PlatformAuditEntry> search(@ParameterObject Pageable pageable) {
        return TenantContext.callAsSystem(() -> audit.platformFeed(pageable));
    }
}
