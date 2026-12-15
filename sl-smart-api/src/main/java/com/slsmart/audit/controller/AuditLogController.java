package com.slsmart.audit.controller;

import com.slsmart.audit.dto.AuditLogFilter;
import com.slsmart.audit.dto.AuditLogResponse;
import com.slsmart.audit.service.AuditService;
import com.slsmart.shared.web.PageResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springdoc.core.annotations.ParameterObject;
import org.springframework.data.domain.Pageable;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/audit-logs")
@Tag(name = "Auditoria", description = "Trilha de auditoria da empresa (somente leitura)")
public class AuditLogController {

    private final AuditService auditService;

    public AuditLogController(AuditService auditService) {
        this.auditService = auditService;
    }

    @GetMapping
    @PreAuthorize("hasAuthority('AUDIT_VIEW')")
    @Operation(summary = "Consultar a trilha de auditoria",
            description = "Ordenação: createdAt, action. Padrão: createdAt desc. Tamanho máximo da página: 100.")
    public PageResponse<AuditLogResponse> search(@Valid @ParameterObject AuditLogFilter filter,
                                                 @ParameterObject Pageable pageable) {
        return auditService.search(filter, pageable);
    }
}
