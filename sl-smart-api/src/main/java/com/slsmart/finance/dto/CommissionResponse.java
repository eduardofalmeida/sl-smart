package com.slsmart.finance.dto;

import com.slsmart.finance.domain.AccountStatus;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

public record CommissionResponse(
        UUID id,
        UUID storeId,
        UUID saleId,
        UUID operatorId,
        BigDecimal amount,
        AccountStatus status,
        Instant settledAt,
        Instant createdAt,
        Long version,
        String operatorName) {
}
