package com.slsmart.reports.service;

import com.slsmart.shared.exception.BusinessRuleException;
import com.slsmart.shared.tenant.StoreContext;
import com.slsmart.shared.tenant.TenantContext;
import java.time.Instant;
import java.util.UUID;

record ReportScope(UUID tenantId, UUID storeId, Instant from, Instant to) {

    static ReportScope of(Instant from, Instant to, boolean allStores) {
        if (from == null || to == null || !from.isBefore(to)) {
            throw new BusinessRuleException("Informe um período válido (início anterior ao fim).");
        }
        return new ReportScope(TenantContext.requireTenantId(), allStores ? null : StoreContext.requireStoreId(),
                from, to);
    }
}
