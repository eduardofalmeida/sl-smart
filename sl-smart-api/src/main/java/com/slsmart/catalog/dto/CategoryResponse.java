package com.slsmart.catalog.dto;

import java.time.Instant;
import java.util.UUID;

public record CategoryResponse(
        UUID id,
        UUID parentId,
        String name,
        String description,
        int sortOrder,
        boolean active,
        String kitchenStationCode,
        boolean serviceFeeExempt,
        long productCount,
        Instant createdAt,
        Instant updatedAt,
        Long version) {
}
