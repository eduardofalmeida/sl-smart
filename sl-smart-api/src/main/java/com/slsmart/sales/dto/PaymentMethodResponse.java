package com.slsmart.sales.dto;

import com.slsmart.sales.domain.PaymentKind;
import java.time.Instant;
import java.util.UUID;

public record PaymentMethodResponse(
        UUID id,
        String name,
        PaymentKind kind,
        boolean opensDrawer,
        boolean requiresConfirmation,
        boolean active,
        int sortOrder,
        Instant createdAt,
        Instant updatedAt,
        Long version) {
}
