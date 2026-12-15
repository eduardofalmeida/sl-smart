package com.slsmart.cash.dto;

import java.time.Instant;
import java.util.UUID;

public record CashRegisterResponse(
        UUID id,
        UUID storeId,
        String name,
        boolean active,
        Instant createdAt,
        Instant updatedAt,
        Long version) {
}
