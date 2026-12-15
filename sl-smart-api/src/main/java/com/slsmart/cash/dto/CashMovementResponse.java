package com.slsmart.cash.dto;

import com.slsmart.cash.domain.CashMovementType;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

public record CashMovementResponse(
        UUID id,
        CashMovementType type,
        BigDecimal amount,
        String notes,
        UUID saleId,
        Instant createdAt) {
}
