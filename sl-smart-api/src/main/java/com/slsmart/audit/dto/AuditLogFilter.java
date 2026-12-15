package com.slsmart.audit.dto;

import jakarta.validation.constraints.Size;
import java.time.Instant;
import java.util.UUID;

public record AuditLogFilter(
        @Size(max = 60) String action,
        @Size(max = 60) String entityType,
        @Size(max = 64) String entityId,
        UUID actorId,
        UUID storeId,
        Instant from,
        Instant to) {
}
