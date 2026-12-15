package com.slsmart.finance.dto;

import com.slsmart.finance.domain.AccountStatus;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

public record AccountReceivableResponse(
        UUID id,
        UUID storeId,
        UUID customerId,
        UUID categoryId,
        UUID costCenterId,
        UUID saleId,
        String description,
        BigDecimal amount,
        BigDecimal paidAmount,
        LocalDate dueDate,
        AccountStatus status,
        Instant settledAt,
        Instant reconciledAt,
        Integer recurrenceIntervalDays,
        String attachmentName,
        String notes,
        Instant createdAt,
        Long version,
        String customerName,
        String categoryName,
        String costCenterName) {
}
