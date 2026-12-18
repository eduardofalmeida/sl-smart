package com.slsmart.delivery.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.slsmart.catalog.service.CatalogPosQuery;
import com.slsmart.catalog.service.CategoryService;
import com.slsmart.customers.service.CustomerLedgerService;
import com.slsmart.customers.service.CustomerService;
import com.slsmart.delivery.domain.DeliveryOrder;
import com.slsmart.delivery.domain.DeliveryStatus;
import com.slsmart.delivery.domain.DeliveryStatusHistory;
import com.slsmart.delivery.domain.FulfillmentType;
import com.slsmart.delivery.dto.DeliveryResponses;
import com.slsmart.delivery.dto.DeliveryStepBackRequest;
import com.slsmart.delivery.repository.DeliveryOrderRepository;
import com.slsmart.delivery.repository.DeliveryStatusHistoryRepository;
import com.slsmart.dining.service.TabService;
import com.slsmart.inventory.service.StockLedger;
import com.slsmart.sales.domain.PaymentKind;
import com.slsmart.sales.service.PaymentMethodService;
import com.slsmart.shared.audit.AuditActions;
import com.slsmart.shared.audit.AuditEvent;
import com.slsmart.shared.exception.BusinessRuleException;
import com.slsmart.shared.tenant.StoreContext;
import com.slsmart.shared.tenant.TenantContext;
import com.slsmart.whatsapp.service.DeliveryNotifyEvent;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.EnumSource;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.test.util.ReflectionTestUtils;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class DeliveryOrderStepBackTest {

    @Mock
    private DeliveryOrderRepository orders;
    @Mock
    private DeliveryStatusHistoryRepository history;
    @Mock
    private DeliverySettingsService settings;
    @Mock
    private CatalogPosQuery catalog;
    @Mock
    private CategoryService categories;
    @Mock
    private TabService tabs;
    @Mock
    private StockLedger ledger;
    @Mock
    private PaymentMethodService paymentMethods;
    @Mock
    private CustomerService customers;
    @Mock
    private CustomerLedgerService loyalty;
    @Mock
    private ApplicationEventPublisher events;

    private DeliveryOrderService service;
    private final UUID tenantId = UUID.randomUUID();
    private final UUID storeId = UUID.randomUUID();
    private final Instant now = Instant.parse("2026-12-15T15:00:00Z");

    @BeforeEach
    void setUp() {
        service = new DeliveryOrderService(orders, history, settings, null, catalog, categories, tabs, ledger,
                paymentMethods, null, null, null, customers, loyalty, null, events, Clock.fixed(now, ZoneOffset.UTC));
        TenantContext.enterTenant(tenantId);
        StoreContext.set(storeId);
        when(orders.saveAndFlush(any(DeliveryOrder.class))).thenAnswer(invocation -> invocation.getArgument(0));
        when(history.findByOrderIdOrderByCreatedAtAsc(any())).thenReturn(List.of());
    }

    @AfterEach
    void tearDown() {
        TenantContext.clear();
        StoreContext.clear();
    }

    @ParameterizedTest
    @CsvSource({"PREPARING, ACCEPTED", "READY, PREPARING", "DISPATCHED, READY"})
    void stepsBackWithReasonHistoryAndAuditOnly(DeliveryStatus from, DeliveryStatus to) {
        DeliveryOrder order = order(from);

        DeliveryResponses.Order response = service.stepBack(order.getId(), new DeliveryStepBackRequest("  pedido errado "));

        assertThat(response.status()).isEqualTo(to);
        ArgumentCaptor<DeliveryStatusHistory> step = ArgumentCaptor.forClass(DeliveryStatusHistory.class);
        verify(history).save(step.capture());
        assertThat(step.getValue().getFromStatus()).isEqualTo(from);
        assertThat(step.getValue().getToStatus()).isEqualTo(to);
        assertThat(step.getValue().getNotes()).isEqualTo("pedido errado");
        assertThat(step.getValue().getCreatedAt()).isEqualTo(now);
        ArgumentCaptor<Object> published = ArgumentCaptor.forClass(Object.class);
        verify(events, org.mockito.Mockito.atLeastOnce()).publishEvent(published.capture());
        assertThat(published.getAllValues()).filteredOn(AuditEvent.class::isInstance).singleElement()
                .satisfies(event -> {
                    AuditEvent audit = (AuditEvent) event;
                    assertThat(audit.action()).isEqualTo(AuditActions.DELIVERY_ORDER_STEPPED_BACK);
                    assertThat(audit.reason()).isEqualTo("pedido errado");
                });
        assertThat(published.getAllValues()).noneMatch(DeliveryNotifyEvent.class::isInstance);
        assertThat(order.getRejectReason()).isNull();
        verifyNoInteractions(tabs, ledger, paymentMethods, customers, loyalty, settings, catalog, categories);
    }

    @Test
    void leavingDispatchClearsCourierAndDispatchTime() {
        DeliveryOrder order = order(DeliveryStatus.DISPATCHED);
        UUID courier = UUID.randomUUID();
        order.assignCourier(courier);
        ReflectionTestUtils.setField(order, "dispatchedAt", now.minusSeconds(600));

        service.stepBack(order.getId(), new DeliveryStepBackRequest("entregador trocou"));

        assertThat(order.getCourierId()).isNull();
        assertThat(order.getDispatchedAt()).isNull();
        assertThat(order.getStatus()).isEqualTo(DeliveryStatus.READY);
    }

    @ParameterizedTest
    @EnumSource(value = DeliveryStatus.class, names = {"NEW", "ACCEPTED", "DELIVERED", "REJECTED", "CANCELLED"})
    void blocksUnsafeStepBacks(DeliveryStatus status) {
        DeliveryOrder order = order(status);

        assertThatThrownBy(() -> service.stepBack(order.getId(), new DeliveryStepBackRequest("motivo")))
                .isInstanceOf(BusinessRuleException.class);

        assertThat(order.getStatus()).isEqualTo(status);
        verify(history, never()).save(any());
        verify(orders, never()).saveAndFlush(any());
        verifyNoInteractions(events, tabs, ledger);
    }

    @Test
    void requiresAReason() {
        DeliveryOrder order = order(DeliveryStatus.READY);

        assertThatThrownBy(() -> service.stepBack(order.getId(), new DeliveryStepBackRequest("   ")))
                .isInstanceOf(BusinessRuleException.class).hasMessageContaining("motivo");
        assertThatThrownBy(() -> service.stepBack(order.getId(), null)).isInstanceOf(BusinessRuleException.class);
        assertThat(order.getStatus()).isEqualTo(DeliveryStatus.READY);
        verify(history, never()).save(any());
    }

    private DeliveryOrder order(DeliveryStatus status) {
        DeliveryOrder order = new DeliveryOrder(tenantId, storeId, UUID.randomUUID(), "D-1", "ABC123",
                FulfillmentType.DELIVERY, "Ana", "11988887777", null, PaymentKind.CASH, true, null);
        order.applyTotals(BigDecimal.TEN, BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO);
        ReflectionTestUtils.setField(order, "id", UUID.randomUUID());
        ReflectionTestUtils.setField(order, "status", status);
        when(orders.lockById(order.getId())).thenReturn(Optional.of(order));
        return order;
    }
}
