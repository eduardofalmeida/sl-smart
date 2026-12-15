package com.slsmart.billing.dto;

import java.math.BigDecimal;

public record PlatformMetricsResponse(BigDecimal mrr, long activeSubscriptions, long trialSubscriptions,
                                      long pastDueSubscriptions, long companies) {
}
