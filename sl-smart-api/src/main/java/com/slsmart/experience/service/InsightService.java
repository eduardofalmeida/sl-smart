package com.slsmart.experience.service;

import com.slsmart.experience.dto.ReplenishmentItem;
import com.slsmart.experience.dto.UpsellItem;
import com.slsmart.inventory.domain.VariantSupplier;
import com.slsmart.inventory.repository.StockBalanceRepository;
import com.slsmart.inventory.service.ReplenishmentMath;
import com.slsmart.inventory.service.SupplierService;
import com.slsmart.inventory.service.VariantSupplierService;
import com.slsmart.reports.repository.SaleItemReportRepository;
import com.slsmart.shared.tenant.StoreContext;
import com.slsmart.shared.tenant.TenantContext;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class InsightService {

    private final StockBalanceRepository balances;
    private final SaleItemReportRepository items;
    private final Clock clock;
    private final VariantSupplierService variantSuppliers;
    private final SupplierService suppliers;

    public InsightService(StockBalanceRepository balances, SaleItemReportRepository items, Clock clock,
                          VariantSupplierService variantSuppliers, SupplierService suppliers) {
        this.variantSuppliers = variantSuppliers;
        this.suppliers = suppliers;
        this.balances = balances;
        this.items = items;
        this.clock = clock;
    }

    @Transactional(readOnly = true)
    public List<ReplenishmentItem> replenishment() {
        UUID tenantId = TenantContext.requireTenantId();
        UUID storeId = StoreContext.requireStoreId();
        List<Object[]> rows = balances.replenishmentRows(tenantId, storeId);
        Map<UUID, VariantSupplier> preferred = variantSuppliers.preferred(rows.stream().map(row -> uuid(row[0])).toList());
        Map<UUID, String> names = suppliers.names(preferred.values().stream().map(VariantSupplier::getSupplierId).toList());
        return rows.stream().map(row -> toReplenish(row, preferred.get(uuid(row[0])), names)).toList();
    }

    @Transactional(readOnly = true)
    public List<UpsellItem> upsell(UUID variantId) {
        UUID tenantId = TenantContext.requireTenantId();
        UUID storeId = StoreContext.requireStoreId();
        return items.frequentlyTogether(tenantId, storeId, variantId, clock.instant().minus(90, ChronoUnit.DAYS)).stream()
                .map(row -> new UpsellItem(uuid(row[0]), String.valueOf(row[1]), ((Number) row[2]).longValue()))
                .toList();
    }

    private static ReplenishmentItem toReplenish(Object[] row, VariantSupplier link, Map<UUID, String> names) {
        BigDecimal qty = decimal(row[3]);
        BigDecimal min = decimal(row[4]);
        BigDecimal suggested = ReplenishmentMath.suggested(qty, min);
        return new ReplenishmentItem(uuid(row[0]), String.valueOf(row[1]),
                row[2] == null ? null : String.valueOf(row[2]), qty, min, suggested,
                link == null ? null : link.getSupplierId(), link == null ? null : names.get(link.getSupplierId()),
                link == null ? null : link.getSupplierCode(), link == null ? null : link.getLastCost(),
                link == null ? null : link.getPurchaseUnit(), link == null ? null : link.getPurchaseFactor(),
                link == null ? null : link.getLeadTimeDays());
    }

    private static UUID uuid(Object value) {
        return value instanceof UUID id ? id : UUID.fromString(value.toString());
    }

    private static BigDecimal decimal(Object value) {
        return value == null ? BigDecimal.ZERO : new BigDecimal(value.toString());
    }
}
