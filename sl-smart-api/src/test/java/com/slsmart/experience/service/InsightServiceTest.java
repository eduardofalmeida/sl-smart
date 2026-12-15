package com.slsmart.experience.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;

import com.slsmart.inventory.repository.StockBalanceRepository;
import com.slsmart.reports.repository.SaleItemReportRepository;
import com.slsmart.shared.tenant.StoreContext;
import com.slsmart.shared.tenant.TenantContext;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class InsightServiceTest {

    @Mock private StockBalanceRepository balances;
    @Mock private SaleItemReportRepository items;
    private InsightService service;
    private final UUID tenantId = UUID.randomUUID();
    private final UUID storeId = UUID.randomUUID();

    @BeforeEach
    void setUp() {
        service = new InsightService(balances, items, Clock.fixed(Instant.parse("2026-10-30T18:00:00Z"), ZoneOffset.UTC));
        TenantContext.enterTenant(tenantId);
        StoreContext.set(storeId);
    }

    @AfterEach
    void tearDown() {
        StoreContext.clear();
        TenantContext.clear();
    }

    @Test
    void mapsReplenishmentAndUpsell() {
        UUID variant = UUID.randomUUID();
        when(balances.replenishmentRows(tenantId, storeId)).thenReturn(List.<Object[]>of(
                new Object[] {variant, "Vinho", "750ml", new BigDecimal("1.000"), new BigDecimal("4.000")}));
        var rows = service.replenishment();
        assertThat(rows).hasSize(1);
        assertThat(rows.getFirst().suggested()).isEqualByComparingTo("7.000");

        when(items.frequentlyTogether(eq(tenantId), eq(storeId), eq(variant), any())).thenReturn(List.<Object[]>of(
                new Object[] {UUID.randomUUID(), "Queijo", 3L}));
        assertThat(service.upsell(variant).getFirst().times()).isEqualTo(3);
    }
}
