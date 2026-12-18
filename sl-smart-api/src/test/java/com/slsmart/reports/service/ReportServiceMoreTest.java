package com.slsmart.reports.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;

import com.slsmart.audit.repository.AuditLogRepository;
import com.slsmart.cash.repository.CashSessionRepository;
import com.slsmart.delivery.repository.DeliveryOrderRepository;
import com.slsmart.finance.repository.AccountPayableRepository;
import com.slsmart.finance.repository.AccountReceivableRepository;
import com.slsmart.finance.repository.CommissionRepository;
import com.slsmart.inventory.repository.StockBalanceRepository;
import com.slsmart.reports.dto.ReportKind;
import com.slsmart.reports.repository.SaleItemReportRepository;
import com.slsmart.sales.repository.SaleRepository;
import com.slsmart.shared.tenant.StoreContext;
import com.slsmart.shared.tenant.TenantContext;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.Pageable;

@ExtendWith(MockitoExtension.class)
class ReportServiceMoreTest {

    @Mock private SaleRepository sales;
    @Mock private SaleItemReportRepository items;
    @Mock private StockBalanceRepository balances;
    @Mock private CashSessionRepository sessions;
    @Mock private AccountReceivableRepository receivables;
    @Mock private AccountPayableRepository payables;
    @Mock private DeliveryOrderRepository deliveries;
    @Mock private CommissionRepository commissions;
    @Mock private AuditLogRepository auditLogs;
    @Mock private com.slsmart.identity.repository.AppUserRepository users;

    private ReportService service;
    private final UUID tenantId = UUID.randomUUID();
    private final Instant from = Instant.parse("2026-10-01T00:00:00Z");
    private final Instant to = Instant.parse("2026-11-01T00:00:00Z");

    @BeforeEach
    void setUp() {
        service = new ReportService(sales, items, balances, sessions, receivables, payables, deliveries, commissions,
                auditLogs, users);
        TenantContext.enterTenant(tenantId);
        StoreContext.set(UUID.randomUUID());
    }

    @AfterEach
    void tearDown() {
        TenantContext.clear();
        StoreContext.clear();
    }

    @Test
    void emptyTablesForRemainingKinds() {
        UUID storeId = StoreContext.requireStoreId();
        when(sales.listInPeriod(eq(tenantId), eq(storeId), eq(from), eq(to), any(Pageable.class))).thenReturn(List.of());
        when(balances.listForReport(eq(tenantId), eq(storeId), any(Pageable.class))).thenReturn(List.of());
        when(sessions.listInPeriod(eq(tenantId), eq(storeId), eq(from), eq(to), any(Pageable.class))).thenReturn(List.of());
        when(deliveries.listInPeriod(eq(tenantId), eq(storeId), eq(from), eq(to), any(Pageable.class))).thenReturn(List.of());
        when(commissions.listInPeriod(eq(tenantId), eq(storeId), eq(from), eq(to), any(Pageable.class))).thenReturn(List.of());
        when(auditLogs.listInPeriod(eq(tenantId), eq(storeId), eq(from), eq(to), any(Pageable.class))).thenReturn(List.of());

        for (ReportKind kind : List.of(ReportKind.SALES, ReportKind.STOCK, ReportKind.CASH, ReportKind.DELIVERY,
                ReportKind.COMMISSIONS, ReportKind.AUDIT)) {
            assertThat(service.table(kind, from, to, false).rows()).isEmpty();
        }
    }
}
