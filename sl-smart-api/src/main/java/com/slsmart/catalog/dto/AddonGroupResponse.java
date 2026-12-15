package com.slsmart.catalog.dto;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

public record AddonGroupResponse(
        UUID id,
        String name,
        String description,
        int minSelect,
        int maxSelect,
        boolean active,
        List<Option> options,
        long productCount,
        Instant createdAt,
        Instant updatedAt,
        Long version) {

    public record Option(UUID id, String name, BigDecimal price, boolean active) {
    }
}
