package com.slsmart.experience.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;

import com.slsmart.delivery.repository.DeliveryOrderRepository;
import com.slsmart.dining.repository.TabRepository;
import com.slsmart.experience.dto.AssistantAskRequest;
import com.slsmart.finance.service.FinanceQueryService;
import com.slsmart.reports.repository.SaleItemReportRepository;
import com.slsmart.reports.service.ReportService;
import com.slsmart.sales.repository.SaleRepository;
import com.slsmart.shared.exception.BusinessRuleException;
import com.slsmart.shared.tenant.StoreAggregationScope;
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
class AssistantServiceTest {

    @Mock private SaleRepository sales;
    @Mock private InsightService insights;
    @Mock private TabRepository tabs;
    @Mock private DeliveryOrderRepository deliveries;
    @Mock private SaleItemReportRepository items;
    @Mock private FinanceQueryService finance;
    @Mock private ReportService reports;
    @Mock private StoreAggregationScope storeAggregation;
    private AssistantService service;
    private final UUID tenantId = UUID.randomUUID();
    private final UUID storeId = UUID.randomUUID();
    private final Instant now = Instant.parse("2026-10-30T18:00:00Z");

    @BeforeEach
    void setUp() {
        service = new AssistantService(sales, insights, tabs, deliveries, items, finance, reports,
                new ControlledQueryResolver(), storeAggregation, Clock.fixed(now, ZoneOffset.UTC));
        TenantContext.enterTenant(tenantId);
        StoreContext.set(storeId);
    }

    @AfterEach
    void tearDown() {
        StoreContext.clear();
        TenantContext.clear();
    }

    @Test
    void rejectsUnknownAndAnswersSalesToday() {
        assertThat(service.catalog()).hasSize(7);
        assertThatThrownBy(() -> service.ask(new AssistantAskRequest("HACK", null, null, null, false)))
                .isInstanceOf(BusinessRuleException.class);
        when(sales.completedTotal(eq(tenantId), eq(storeId), any(), any())).thenReturn(new BigDecimal("80.00"));
        when(sales.completedCount(eq(tenantId), eq(storeId), any(), any())).thenReturn(2L);
        var answer = service.ask(new AssistantAskRequest("SALES_TODAY", null, null, null, false));
        assertThat(answer.data().get("count")).isEqualTo(2L);
        when(tabs.countOpen(tenantId, storeId)).thenReturn(3L);
        assertThat(service.ask(new AssistantAskRequest("OPEN_TABS", null, null, null, false)).data().get("count"))
                .isEqualTo(3L);
        when(insights.replenishment()).thenReturn(List.of());
        assertThat(service.ask(new AssistantAskRequest("LOW_STOCK", null, null, null, false)).data()).containsKey("items");
        when(finance.dre(any(), any(), eq(false))).thenReturn(new com.slsmart.finance.dto.DreResponse(
                now, now, new BigDecimal("10.00"), BigDecimal.ZERO, BigDecimal.ZERO, new BigDecimal("10.00"),
                BigDecimal.ZERO, BigDecimal.ZERO));
        assertThat((java.math.BigDecimal) service.ask(new AssistantAskRequest("DRE", null, null, null, false)).data().get("profit"))
                .isEqualByComparingTo("10.00");
        assertThat(service.ask(new AssistantAskRequest(null, "faturamento de hoje", null, null, false)).key())
                .isEqualTo("SALES_TODAY");
    }
}
