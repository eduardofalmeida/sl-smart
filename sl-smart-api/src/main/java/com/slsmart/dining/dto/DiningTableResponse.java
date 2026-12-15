package com.slsmart.dining.dto;

import com.slsmart.dining.domain.TableStatus;
import java.time.Instant;
import java.util.UUID;

public record DiningTableResponse(
        UUID id,
        UUID storeId,
        String name,
        int seats,
        TableStatus status,
        int posX,
        int posY,
        boolean active,
        String qrToken,
        UUID openTabId,
        String openTabNumber,
        Instant updatedAt,
        Long version) {
}
