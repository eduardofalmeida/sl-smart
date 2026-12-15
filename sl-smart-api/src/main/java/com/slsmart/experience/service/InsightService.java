package com.slsmart.experience.service;

import com.slsmart.experience.dto.ReplenishmentItem;
import com.slsmart.experience.dto.UpsellItem;
import com.slsmart.inventory.repository.StockBalanceRepository;
import com.slsmart.reports.repository.SaleItemReportRepository;
import com.slsmart.shared.tenant.StoreContext;
import com.slsmart.shared.tenant.TenantContext;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class InsightService {

    private final StockBalanceRepository balances;
    private final SaleItemReportRepository items;
    private final Clock clock;

    public InsightService(StockBalanceRepository balances, SaleItemReportRepository items, Clock clock) {
        this.balances = balances;
        this.items = items;
        this.clock = clock;
    }

    @Transactional(readOnly = true)
    public List<ReplenishmentItem> replenishment() {
        UUID tenantId = TenantContext.requireTenantId();
        UUID storeId = StoreContext.requireStoreId();
        return balances.replenishmentRows(tenantId, storeId).stream().map(InsightService::toReplenish).toList();
    }

    @Transactional(readOnly = true)
    public List<UpsellItem> upsell(UUID variantId) {
        UUID tenantId = TenantContext.requireTenantId();
        UUID storeId = StoreContext.requireStoreId();
        return items.frequentlyTogether(tenantId, storeId, variantId, clock.instant().minus(90, ChronoUnit.DAYS)).stream()
                .map(row -> new UpsellItem(uuid(row[0]), String.valueOf(row[1]), ((Number) row[2]).longValue()))
                .toList();
    }

    private static ReplenishmentItem toReplenish(Object[] row) {
        BigDecimal qty = decimal(row[3]);
        BigDecimal min = decimal(row[4]);
        BigDecimal suggested = min.multiply(BigDecimal.valueOf(2)).subtract(qty);
        if (suggested.signum() < 0) {
            suggested = BigDecimal.ZERO;
        }
        return new ReplenishmentItem(uuid(row[0]), String.valueOf(row[1]),
                row[2] == null ? null : String.valueOf(row[2]), qty, min, suggested);
    }

    private static UUID uuid(Object value) {
        return value instanceof UUID id ? id : UUID.fromString(value.toString());
    }

    private static BigDecimal decimal(Object value) {
        return value == null ? BigDecimal.ZERO : new BigDecimal(value.toString());
    }
}
