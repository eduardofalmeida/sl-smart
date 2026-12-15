package com.slsmart.billing.dto;

import com.slsmart.billing.domain.BillingCycle;
import com.slsmart.billing.domain.SubscriptionStatus;
import java.time.Instant;
import java.util.UUID;

public record SubscriptionResponse(
        UUID id,
        UUID tenantId,
        String tenantName,
        PlanResponse plan,
        SubscriptionStatus status,
        BillingCycle billingCycle,
        Instant trialEndsAt,
        Instant currentPeriodStart,
        Instant currentPeriodEnd,
        Instant createdAt,
        long version) {
}
