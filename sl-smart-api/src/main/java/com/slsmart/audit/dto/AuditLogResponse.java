package com.slsmart.audit.dto;

import com.fasterxml.jackson.annotation.JsonRawValue;
import java.time.Instant;
import java.util.UUID;

public record AuditLogResponse(
        UUID id,
        UUID storeId,
        String actorType,
        UUID actorId,
        String actorEmail,
        String action,
        String entityType,
        String entityId,
        @JsonRawValue String oldValue,
        @JsonRawValue String newValue,
        String reason,
        String requestId,
        String ipAddress,
        Instant createdAt) {
}
