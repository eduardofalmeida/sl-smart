package com.slsmart.billing.service;

import com.slsmart.billing.domain.Plan;
import com.slsmart.billing.dto.PlanResponse;

final class PlanResponses {

    private PlanResponses() {
    }

    static PlanResponse of(Plan plan) {
        return new PlanResponse(plan.getId(), plan.getCode(), plan.getName(), plan.getDescription(),
                plan.getMonthlyPrice(), plan.getYearlyPrice(), plan.getMaxStores(), plan.getMaxUsers(),
                plan.isDeliveryEnabled(), plan.isWhatsappEnabled(), plan.isFinanceEnabled(), plan.isAdvancedReports(),
                plan.isActive(), plan.getCreatedAt(), plan.getVersion() == null ? 0 : plan.getVersion());
    }
}
