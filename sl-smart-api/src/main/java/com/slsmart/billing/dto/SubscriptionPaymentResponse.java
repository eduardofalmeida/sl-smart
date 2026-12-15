package com.slsmart.billing.dto;

import com.slsmart.billing.domain.PaymentStatus;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

public record SubscriptionPaymentResponse(
        UUID id,
        UUID subscriptionId,
        BigDecimal amount,
        PaymentStatus status,
        Instant dueAt,
        Instant paidAt,
        String reference) {
}
