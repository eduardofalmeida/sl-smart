package com.slsmart.finance.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;

import com.slsmart.delivery.domain.StoreSettings;
import com.slsmart.delivery.repository.StoreSettingsRepository;
import com.slsmart.finance.domain.CategoryKind;
import com.slsmart.finance.dto.CommissionSettingsRequest;
import com.slsmart.finance.repository.AccountPayableRepository;
import com.slsmart.finance.repository.AccountReceivableRepository;
import com.slsmart.customers.service.CustomerService;
import com.slsmart.finance.repository.CommissionRepository;
import com.slsmart.identity.repository.AppUserRepository;
import com.slsmart.sales.service.SalesCustomerQuery;
import com.slsmart.shared.exception.BusinessRuleException;
import com.slsmart.shared.tenant.StoreContext;
import com.slsmart.shared.tenant.TenantContext;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class FinanceQueryServiceTest {

    @Mock
    private SalesCustomerQuery sales;
    @Mock
    private AccountReceivableRepository receivables;
    @Mock
    private AccountPayableRepository payables;
    @Mock
    private CommissionRepository commissions;
    @Mock
    private StoreSettingsRepository settings;
    @Mock
    private CustomerService customers;
    @Mock
    private AppUserRepository users;

    private FinanceQueryService service;
    private final UUID tenantId = UUID.randomUUID();
    private final UUID storeId = UUID.randomUUID();

    @BeforeEach
    void setUp() {
        service = new FinanceQueryService(sales, receivables, payables, commissions, settings, customers, users,
                Clock.fixed(Instant.parse("2026-11-03T15:00:00Z"), ZoneOffset.UTC));
        TenantContext.enterTenant(tenantId);
        StoreContext.set(storeId);
    }

    @AfterEach
    void tearDown() {
        TenantContext.clear();
        StoreContext.clear();
    }

    @Test
    void cashFlowDreAndSettings() {
        Instant from = Instant.parse("2026-10-01T00:00:00Z");
        Instant to = Instant.parse("2026-11-01T00:00:00Z");
        when(sales.confirmedInflows(eq(tenantId), eq(storeId), eq(from), eq(to))).thenReturn(new BigDecimal("100.00"));
        when(receivables.settledBetween(eq(tenantId), eq(storeId), eq(from), eq(to))).thenReturn(new BigDecimal("20.00"));
        when(payables.settledBetween(eq(tenantId), eq(storeId), eq(from), eq(to), eq(null)))
                .thenReturn(new BigDecimal("30.00"));
        when(commissions.settledBetween(eq(tenantId), eq(storeId), eq(from), eq(to))).thenReturn(new BigDecimal("5.00"));
        when(sales.completedTotal(eq(tenantId), eq(storeId), eq(from), eq(to))).thenReturn(new BigDecimal("200.00"));
        when(payables.settledBetween(eq(tenantId), eq(storeId), eq(from), eq(to), eq(CategoryKind.COGS)))
                .thenReturn(new BigDecimal("40.00"));
        when(payables.settledBetween(eq(tenantId), eq(storeId), eq(from), eq(to), eq(CategoryKind.EXPENSE)))
                .thenReturn(new BigDecimal("15.00"));

        var flow = service.cashFlow(from, to, false);
        assertThat(flow.inflows()).isEqualByComparingTo("120.00");
        assertThat(flow.outflows()).isEqualByComparingTo("35.00");
        assertThat(flow.net()).isEqualByComparingTo("85.00");

        var dre = service.dre(from, to, false);
        assertThat(dre.revenue()).isEqualByComparingTo("200.00");
        assertThat(dre.cogs()).isEqualByComparingTo("40.00");
        assertThat(dre.expenses()).isEqualByComparingTo("20.00");
        assertThat(dre.commissions()).isEqualByComparingTo("5.00");
        assertThat(dre.profit()).isEqualByComparingTo("140.00");

        StoreSettings row = new StoreSettings(tenantId, storeId);
        when(settings.findByStoreId(storeId)).thenReturn(Optional.of(row));
        when(settings.saveAndFlush(row)).thenReturn(row);
        assertThat(service.settings().commissionPercent()).isEqualByComparingTo("0.00");
        assertThat(service.updateSettings(new CommissionSettingsRequest(new BigDecimal("8.50"))).commissionPercent())
                .isEqualByComparingTo("8.50");
        assertThatThrownBy(() -> service.cashFlow(to, from, false)).isInstanceOf(BusinessRuleException.class);
        assertThatThrownBy(() -> service.dre(null, to, true)).isInstanceOf(BusinessRuleException.class);
    }

    @Test
    void readingGroupsOpenBalancesWithoutChangingProfitOrCashFlow() {
        Instant from = Instant.parse("2026-10-01T00:00:00Z");
        Instant to = Instant.parse("2026-11-01T00:00:00Z");
        when(sales.confirmedInflows(tenantId, storeId, from, to)).thenReturn(new BigDecimal("100.00"));
        when(receivables.settledBetween(tenantId, storeId, from, to)).thenReturn(new BigDecimal("20.00"));
        when(payables.settledBetween(tenantId, storeId, from, to, null)).thenReturn(new BigDecimal("30.00"));
        when(commissions.settledBetween(tenantId, storeId, from, to)).thenReturn(new BigDecimal("5.00"));
        when(sales.completedTotal(tenantId, storeId, from, to)).thenReturn(new BigDecimal("200.00"));
        when(payables.settledBetween(tenantId, storeId, from, to, CategoryKind.COGS)).thenReturn(new BigDecimal("40.00"));
        when(payables.settledBetween(tenantId, storeId, from, to, CategoryKind.EXPENSE)).thenReturn(new BigDecimal("15.00"));
        when(receivables.openAmountsByDueDate(tenantId, storeId)).thenReturn(List.of(
                new Object[] {LocalDate.of(2026, 11, 1), new BigDecimal("10.00"), 1L},
                new Object[] {LocalDate.of(2026, 11, 3), new BigDecimal("4.00"), 1L},
                new Object[] {LocalDate.of(2026, 11, 20), new BigDecimal("6.00"), 2L},
                new Object[] {LocalDate.of(2026, 12, 15), new BigDecimal("10.00"), 1L}));
        when(payables.openAmountsByDueDate(tenantId, storeId)).thenReturn(List.of());
        UUID customerId = UUID.randomUUID();
        when(receivables.openByCustomer(eq(tenantId), eq(storeId), any())).thenReturn(List.<Object[]>of(
                new Object[] {customerId, new BigDecimal("30.00")}));
        when(customers.names(List.of(customerId))).thenReturn(Map.of(customerId, "Maria"));
        when(payables.settledByCategory(tenantId, storeId, from, to)).thenReturn(List.<Object[]>of(
                new Object[] {"Aluguel", CategoryKind.EXPENSE, new BigDecimal("15.00")}));
        when(sales.confirmedInflowLines(tenantId, storeId, from, to, FinanceQueryService.MOVEMENT_LIMIT)).thenReturn(List.of(
                new SalesCustomerQuery.InflowLine(from, "PIX", new BigDecimal("100.00"), "V-1")));
        when(receivables.settledLines(eq(tenantId), eq(storeId), eq(from), eq(to), any())).thenReturn(List.<Object[]>of(
                new Object[] {from, "Fiado", new BigDecimal("20.00")}));
        when(payables.settledLines(eq(tenantId), eq(storeId), eq(from), eq(to), any())).thenReturn(List.<Object[]>of());
        when(commissions.settledLines(eq(tenantId), eq(storeId), eq(from), eq(to), any())).thenReturn(List.<Object[]>of());

        var reading = service.reading(from, to, false);

        assertThat(reading.dre().profit()).isEqualByComparingTo("140.00");
        assertThat(reading.flow().inflows()).isEqualByComparingTo("120.00");
        assertThat(reading.flow().outflows()).isEqualByComparingTo("35.00");
        assertThat(reading.flow().net()).isEqualByComparingTo(reading.flow().inflows().subtract(reading.flow().outflows()));
        assertThat(reading.flow().saleInflows().add(reading.flow().receivableInflows())).isEqualByComparingTo("120.00");
        assertThat(reading.position().openReceivables()).isEqualByComparingTo("30.00");
        assertThat(reading.position().overdueReceivables()).isEqualByComparingTo("10.00");
        assertThat(reading.position().receivableAging()).extracting(bucket -> bucket.key())
                .containsExactly("OVERDUE", "DUE_7", "DUE_30", "LATER");
        assertThat(reading.openReceivablesByCustomer()).singleElement().satisfies(row -> {
            assertThat(row.name()).isEqualTo("Maria");
            assertThat(row.amount()).isEqualByComparingTo("30.00");
        });
        assertThat(reading.settledByCategory()).singleElement().satisfies(row ->
                assertThat(row.amount()).isEqualByComparingTo("15.00"));
        assertThat(reading.movements()).extracting(movement -> movement.source())
                .containsExactly("SALE_PAYMENT", "RECEIVABLE");
        assertThat(reading.movementsTruncated()).isFalse();
    }
}
