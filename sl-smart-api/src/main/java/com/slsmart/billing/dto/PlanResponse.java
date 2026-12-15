package com.slsmart.billing.dto;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

public record PlanResponse(
        UUID id,
        String code,
        String name,
        String description,
        BigDecimal monthlyPrice,
        BigDecimal yearlyPrice,
        int maxStores,
        int maxUsers,
        boolean deliveryEnabled,
        boolean whatsappEnabled,
        boolean financeEnabled,
        boolean advancedReports,
        boolean active,
        Instant createdAt,
        long version) {
}
