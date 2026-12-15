package com.slsmart.billing.gateway;

import java.math.BigDecimal;
import java.util.UUID;

public record ChargeRequest(UUID tenantId, UUID subscriptionId, BigDecimal amount, String reference) {
}
