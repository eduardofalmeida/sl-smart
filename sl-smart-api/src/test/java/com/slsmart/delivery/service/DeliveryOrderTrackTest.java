package com.slsmart.delivery.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.slsmart.delivery.domain.DeliveryOrder;
import com.slsmart.delivery.domain.DeliveryStatus;
import com.slsmart.delivery.domain.FulfillmentType;
import com.slsmart.delivery.dto.DeliveryResponses;
import com.slsmart.delivery.repository.DeliveryOrderRepository;
import com.slsmart.delivery.repository.DeliveryStatusHistoryRepository;
import com.slsmart.sales.domain.PaymentKind;
import com.slsmart.shared.tenant.StoreContext;
import com.slsmart.shared.tenant.TenantContext;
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
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.Pageable;
import org.springframework.test.util.ReflectionTestUtils;

@ExtendWith(MockitoExtension.class)
class DeliveryOrderTrackTest {

    @Mock
    private DeliveryOrderRepository orders;
    @Mock
    private DeliveryStatusHistoryRepository history;

    private DeliveryOrderService service;
    private final UUID tenantId = UUID.randomUUID();
    private final UUID storeId = UUID.randomUUID();
    private final Clock clock = Clock.fixed(Instant.parse("2026-11-03T15:00:00Z"), ZoneOffset.UTC);

    @BeforeEach
    void setUp() {
        service = new DeliveryOrderService(orders, history, null, null, null, null, null, null, null, null, null, null,
                null, null, null, null, clock);
        TenantContext.enterTenant(tenantId);
        StoreContext.set(storeId);
    }

    @AfterEach
    void tearDown() {
        TenantContext.clear();
        StoreContext.clear();
    }

    @Test
    void trackByPhoneIgnoraTelefoneCurto() {
        assertThat(service.trackByPhone("1199")).isEmpty();
    }

    @Test
    void trackByPhoneDevolveResumoDosPedidosRecentes() {
        DeliveryOrder order = new DeliveryOrder(tenantId, storeId, UUID.randomUUID(), "D-1", "ABC123",
                FulfillmentType.DELIVERY, "Ana", "11988887777", null, PaymentKind.CASH, true, null);
        order.applyTotals(BigDecimal.TEN, BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO);
        ReflectionTestUtils.setField(order, "status", DeliveryStatus.PREPARING);
        ReflectionTestUtils.setField(order, "createdAt", Instant.parse("2026-11-01T12:00:00Z"));
        when(orders.findRecentByPhone(eq(storeId), eq("11988887777"), eq("11988887777"), eq("5511988887777"),
                any(Instant.class), any(Pageable.class))).thenReturn(List.of(order));

        List<DeliveryResponses.OrderSummary> rows = service.trackByPhone("(11) 98888-7777");

        assertThat(rows).hasSize(1);
        assertThat(rows.getFirst().number()).isEqualTo("D-1");
        assertThat(rows.getFirst().status()).isEqualTo(DeliveryStatus.PREPARING);
        verify(orders).findRecentByPhone(eq(storeId), eq("11988887777"), eq("11988887777"), eq("5511988887777"),
                any(Instant.class), any(Pageable.class));
    }

    @Test
    void trackIncluiHistorico() {
        UUID orderId = UUID.randomUUID();
        DeliveryOrder order = new DeliveryOrder(tenantId, storeId, UUID.randomUUID(), "D-1", "ABC123",
                FulfillmentType.DELIVERY, "Ana", "11988887777", null, PaymentKind.CASH, true, null);
        ReflectionTestUtils.setField(order, "id", orderId);
        when(orders.findByStoreIdAndTrackingCode(storeId, "ABC123")).thenReturn(Optional.of(order));
        when(history.findByOrderIdOrderByCreatedAtAsc(orderId)).thenReturn(List.of());

        DeliveryResponses.PublicTracking response = service.track("ABC123", "11988887777");

        assertThat(response.trackingCode()).isEqualTo("ABC123");
        assertThat(response.customerName()).isEqualTo("Ana");
        assertThat(response.history()).isEmpty();
    }

    @Test
    void listTrazAbertosEOsEncerradosRecentes() {
        DeliveryOrder open = order("D-1", DeliveryStatus.NEW);
        DeliveryOrder delivered = order("D-9", DeliveryStatus.DELIVERED);
        when(orders.findByStoreIdAndStatusInOrderByCreatedAtDesc(eq(storeId),
                eq(List.of(DeliveryStatus.NEW, DeliveryStatus.ACCEPTED, DeliveryStatus.PREPARING,
                        DeliveryStatus.READY, DeliveryStatus.DISPATCHED)),
                any(Pageable.class))).thenReturn(List.of(open));
        when(orders.findByStoreIdAndStatusOrderByCreatedAtDesc(eq(storeId), eq(DeliveryStatus.DELIVERED),
                any(Pageable.class))).thenReturn(List.of(delivered));
        when(orders.findByStoreIdAndStatusOrderByCreatedAtDesc(eq(storeId), eq(DeliveryStatus.REJECTED),
                any(Pageable.class))).thenReturn(List.of());
        when(orders.findByStoreIdAndStatusOrderByCreatedAtDesc(eq(storeId), eq(DeliveryStatus.CANCELLED),
                any(Pageable.class))).thenReturn(List.of());

        List<DeliveryResponses.Order> rows = service.list(null);

        assertThat(rows).extracting(DeliveryResponses.Order::number).containsExactly("D-1", "D-9");
        assertThat(rows).extracting(DeliveryResponses.Order::status)
                .containsExactly(DeliveryStatus.NEW, DeliveryStatus.DELIVERED);
    }

    private DeliveryOrder order(String number, DeliveryStatus status) {
        DeliveryOrder row = new DeliveryOrder(tenantId, storeId, UUID.randomUUID(), number, "CODE" + number,
                FulfillmentType.PICKUP, "Ana", "11988887777", null, PaymentKind.PIX, true, null);
        row.applyTotals(BigDecimal.TEN, BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO);
        ReflectionTestUtils.setField(row, "status", status);
        return row;
    }
}
