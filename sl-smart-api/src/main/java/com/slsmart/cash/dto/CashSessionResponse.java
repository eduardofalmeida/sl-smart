package com.slsmart.cash.dto;

import com.slsmart.cash.domain.CashSessionStatus;
import io.swagger.v3.oas.annotations.media.Schema;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

public record CashSessionResponse(
        UUID id,
        UUID storeId,
        UUID registerId,
        String registerName,
        UUID openedBy,
        Instant openedAt,
        Instant closedAt,
        UUID closedBy,
        CashSessionStatus status,
        BigDecimal openingFund,
        BigDecimal expectedCash,
        BigDecimal countedCash,
        BigDecimal difference,
        String notes,
        @Schema(description = "Taxa de serviço das vendas concluídas na sessão (D-124).") BigDecimal serviceFeeTotal,
        List<CashMovementResponse> movements,
        Instant createdAt,
        Instant updatedAt,
        Long version) {
}
