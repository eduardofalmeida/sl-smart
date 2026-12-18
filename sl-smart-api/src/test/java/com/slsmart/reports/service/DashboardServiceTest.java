package com.slsmart.reports.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.slsmart.cash.repository.CashSessionRepository;
import com.slsmart.delivery.repository.DeliveryOrderRepository;
import com.slsmart.dining.repository.DiningTableRepository;
import com.slsmart.dining.repository.TabRepository;
import com.slsmart.finance.dto.CashFlowResponse;
import com.slsmart.finance.dto.DreResponse;
import com.slsmart.finance.repository.AccountPayableRepository;
import com.slsmart.finance.repository.AccountReceivableRepository;
import com.slsmart.finance.service.FinanceQueryService;
import com.slsmart.identity.domain.AppUser;
import com.slsmart.identity.repository.AppUserRepository;
import com.slsmart.inventory.repository.StockBalanceRepository;
import com.slsmart.inventory.repository.StockMovementRepository;
import com.slsmart.reports.repository.SaleItemReportRepository;
import com.slsmart.sales.domain.PaymentKind;
import com.slsmart.sales.repository.PaymentRepository;
import com.slsmart.sales.repository.SaleRepository;
import com.slsmart.shared.exception.BusinessRuleException;
import com.slsmart.shared.tenant.StoreContext;
import com.slsmart.shared.tenant.TenantContext;
import java.math.BigDecimal;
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
class DashboardServiceTest {

    @Mock private SaleRepository sales;
    @Mock private PaymentRepository payments;
    @Mock private SaleItemReportRepository items;
    @Mock private StockBalanceRepository balances;
    @Mock private StockMovementRepository movements;
    @Mock private AccountReceivableRepository receivables;
    @Mock private AccountPayableRepository payables;
    @Mock private FinanceQueryService finance;
    @Mock private DiningTableRepository tables;
    @Mock private TabRepository tabs;
    @Mock private DeliveryOrderRepository deliveries;
    @Mock private CashSessionRepository sessions;
    @Mock private AppUserRepository users;

    private DashboardService service;
    private final UUID tenantId = UUID.randomUUID();
    private final UUID storeId = UUID.randomUUID();
    private final Instant from = Instant.parse("2026-10-01T00:00:00Z");
    private final Instant to = Instant.parse("2026-11-01T00:00:00Z");

    @BeforeEach
    void setUp() {
        service = new DashboardService(sales, payments, items, balances, movements, receivables, payables, finance,
                tables, tabs, deliveries, sessions, users);
        TenantContext.enterTenant(tenantId);
        StoreContext.set(storeId);
    }

    @AfterEach
    void tearDown() {
        TenantContext.clear();
        StoreContext.clear();
    }

    @Test
    void aggregatesRealNumbersAndRejectsInvalidPeriod() {
        when(sales.completedTotal(tenantId, storeId, from, to)).thenReturn(new BigDecimal("200.00"));
        when(sales.completedCount(tenantId, storeId, from, to)).thenReturn(4L);
        when(payments.confirmedByKind(tenantId, storeId, from, to))
                .thenReturn(List.<Object[]>of(new Object[] {PaymentKind.PIX, new BigDecimal("80.00"), 2L}));
        when(sales.completedByChannel(tenantId, storeId, from, to))
                .thenReturn(List.<Object[]>of(new Object[] {"PDV", new BigDecimal("200.00"), 4L}));
        when(sales.completedByHour(tenantId, storeId, from, to))
                .thenReturn(List.<Object[]>of(new Object[] {18, new BigDecimal("50.00"), 1L}));
        when(items.soldByProduct(eq(tenantId), eq(storeId), eq(from), eq(to), any(Pageable.class)))
                .thenReturn(List.<Object[]>of(new Object[] {"Vinho", new BigDecimal("90.00"), 3L}));
        when(balances.countLowStock(tenantId, storeId)).thenReturn(2L);
        when(balances.countStockouts(tenantId, storeId)).thenReturn(1L);
        when(balances.inventoryValue(tenantId, storeId)).thenReturn(new BigDecimal("1500.00"));
        when(movements.lossesBetween(tenantId, storeId, from, to)).thenReturn(new BigDecimal("12.00"));
        when(receivables.openRemaining(tenantId, storeId)).thenReturn(new BigDecimal("30.00"));
        when(payables.openRemaining(tenantId, storeId)).thenReturn(new BigDecimal("10.00"));
        when(finance.dre(from, to, false)).thenReturn(new DreResponse(from, to, new BigDecimal("200.00"),
                new BigDecimal("40.00"), new BigDecimal("20.00"), new BigDecimal("140.00"), new BigDecimal("5.00"),
                BigDecimal.ZERO));
        when(finance.cashFlow(from, to, false)).thenReturn(new CashFlowResponse(from, to, new BigDecimal("120.00"),
                new BigDecimal("35.00"), new BigDecimal("85.00")));
        when(tables.countOccupied(tenantId, storeId)).thenReturn(3L);
        when(tabs.countOpen(tenantId, storeId)).thenReturn(4L);
        when(deliveries.countOpen(tenantId, storeId)).thenReturn(2L);
        when(sessions.countOpen(tenantId, storeId)).thenReturn(1L);
        UUID operatorId = UUID.randomUUID();
        AppUser operator = mock(AppUser.class);
        when(operator.getId()).thenReturn(operatorId);
        when(operator.getFullName()).thenReturn("Ana");
        when(users.findAllById(List.of(operatorId))).thenReturn(List.of(operator));
        when(sales.operatorStats(tenantId, storeId, from, to))
                .thenReturn(List.<Object[]>of(new Object[] {operatorId, new BigDecimal("200.00"), 1L, new BigDecimal("5.00")}));

        var dash = service.dashboard(from, to, false);
        assertThat(dash.sales().revenue()).isEqualByComparingTo("200.00");
        assertThat(dash.sales().count()).isEqualTo(4);
        assertThat(dash.sales().averageTicket()).isEqualByComparingTo("50.00");
        assertThat(dash.sales().byPayment()).hasSize(1);
        assertThat(dash.topProducts().getFirst().name()).isEqualTo("Vinho");
        assertThat(dash.stock().lowStock()).isEqualTo(2);
        assertThat(dash.finance().projectedBalance()).isEqualByComparingTo("105.00");
        assertThat(dash.finance().estimatedProfit()).isEqualByComparingTo("140.00");
        assertThat(dash.operations().openTabs()).isEqualTo(4);
        assertThat(dash.team()).hasSize(1);
        assertThat(dash.team().getFirst().operatorName()).isEqualTo("Ana");
        assertThatThrownBy(() -> service.dashboard(to, from, false)).isInstanceOf(BusinessRuleException.class);
    }
}
