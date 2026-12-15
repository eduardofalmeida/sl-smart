package com.slsmart.billing.dto;

import com.slsmart.billing.domain.BillingCycle;
import jakarta.validation.constraints.NotNull;
import java.util.UUID;

public record ChangePlanRequest(@NotNull UUID planId, @NotNull BillingCycle billingCycle) {
}
