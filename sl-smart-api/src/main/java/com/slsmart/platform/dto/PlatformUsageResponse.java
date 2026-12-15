package com.slsmart.platform.dto;

import com.slsmart.billing.domain.SubscriptionStatus;

/** Uso atual contra o teto do plano. Sem assinatura, os tetos ficam nulos. */
public record PlatformUsageResponse(
        long activeStores,
        Integer maxStores,
        long activeUsers,
        Integer maxUsers,
        SubscriptionStatus subscriptionStatus) {
}
