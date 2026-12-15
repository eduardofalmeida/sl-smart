package com.slsmart.kitchen.dto;

import com.slsmart.kitchen.domain.KitchenItemStatus;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

public record KitchenTicketResponse(
        UUID id,
        UUID storeId,
        UUID stationId,
        String stationName,
        UUID tabId,
        String tabNumber,
        String tableName,
        String number,
        KitchenItemStatus status,
        boolean overdue,
        boolean alerted,
        Instant createdAt,
        List<Item> items) {

    public record Item(
            UUID id,
            UUID tabItemId,
            String displayName,
            BigDecimal quantity,
            String notes,
            String addons,
            KitchenItemStatus status,
            boolean alerted,
            boolean overdue,
            Instant sentAt,
            Instant startedAt,
            Instant readyAt,
            Instant deliveredAt) {
    }
}
