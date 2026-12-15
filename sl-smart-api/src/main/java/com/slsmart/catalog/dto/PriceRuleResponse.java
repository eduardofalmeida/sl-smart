package com.slsmart.catalog.dto;

import com.slsmart.catalog.domain.DiscountType;
import com.slsmart.catalog.domain.PriceRuleTarget;
import com.slsmart.tenant.dto.StoreSummary;
import io.swagger.v3.oas.annotations.media.Schema;
import java.math.BigDecimal;
import java.time.DayOfWeek;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;
import java.util.UUID;

public record PriceRuleResponse(
        UUID id,
        String name,
        String description,
        DiscountType discountType,
        BigDecimal discountValue,
        LocalDate startDate,
        LocalDate endDate,
        List<DayOfWeek> daysOfWeek,
        @Schema(type = "string", example = "17:00") LocalTime startTime,
        @Schema(type = "string", example = "20:00") LocalTime endTime,
        boolean active,
        List<Target> targets,
        @Schema(description = "Verdadeiro quando vale para todas as lojas.") boolean allStores,
        List<StoreSummary> stores,
        Instant createdAt,
        Instant updatedAt,
        Long version) {

    public record Target(PriceRuleTarget.Kind kind, UUID id, String name) {
    }
}
