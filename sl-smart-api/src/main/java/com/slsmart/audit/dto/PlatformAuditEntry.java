package com.slsmart.audit.dto;

import java.time.Instant;
import java.util.UUID;

/** Linha de auditoria da plataforma. Não carrega JSON anterior/novo, IP, segredo nem senha. */
public record PlatformAuditEntry(
        UUID id,
        Instant createdAt,
        String action,
        String actorType,
        String actorEmail,
        String entityType,
        String entityId,
        UUID tenantId,
        String tenantName,
        String reason) {
}
