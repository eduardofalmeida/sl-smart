package com.slsmart.delivery.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.slsmart.delivery.domain.Coupon;
import com.slsmart.delivery.domain.CouponKind;
import com.slsmart.delivery.domain.Courier;
import com.slsmart.delivery.domain.DeliveryZone;
import com.slsmart.delivery.domain.StoreHours;
import com.slsmart.delivery.domain.StockDeductOn;
import com.slsmart.delivery.domain.StoreSettings;
import com.slsmart.delivery.domain.StorefrontTheme;
import com.slsmart.delivery.dto.AcceptingOrdersRequest;
import com.slsmart.delivery.dto.DeliverySettingsRequest;
import com.slsmart.delivery.dto.CouponRequest;
import com.slsmart.delivery.repository.CouponRepository;
import com.slsmart.delivery.repository.CourierRepository;
import com.slsmart.delivery.repository.DeliveryOrderRepository;
import com.slsmart.delivery.repository.DeliveryZoneRepository;
import com.slsmart.delivery.repository.StoreHoursRepository;
import com.slsmart.delivery.repository.StoreSettingsRepository;
import com.slsmart.shared.tenant.CrossTenantGuard;
import com.slsmart.shared.tenant.StoreContext;
import com.slsmart.shared.tenant.TenantContext;
import com.slsmart.shared.exception.BusinessRuleException;
import com.slsmart.tenant.service.StoreService;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalTime;
import java.time.ZoneId;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

@ExtendWith(MockitoExtension.class)
class DeliverySettingsServiceTest {

    @Mock
    private StoreSettingsRepository settings;
    @Mock
    private StoreHoursRepository hours;
    @Mock
    private DeliveryZoneRepository zones;
    @Mock
    private CourierRepository couriers;
    @Mock
    private CouponRepository coupons;
    @Mock
    private DeliveryOrderRepository orders;
    @Mock
    private StoreService stores;
    @Mock
    private CrossTenantGuard crossTenantGuard;

    private DeliverySettingsService service;
    private final UUID tenantId = UUID.randomUUID();
    private final UUID storeId = UUID.randomUUID();
    private final Clock clock = Clock.fixed(Instant.parse("2026-11-03T15:00:00Z"), ZoneId.of("UTC"));

    @BeforeEach
    void setUp() {
        service = new DeliverySettingsService(settings, hours, zones, couriers, coupons, orders, stores,
                crossTenantGuard, clock);
        TenantContext.enterTenant(tenantId);
        StoreContext.set(storeId);
    }

    @AfterEach
    void tearDown() {
        TenantContext.clear();
        StoreContext.clear();
    }

    @Test
    void isOpenNowRespeitaHorarioQuandoAceitando() {
        StoreHours today = new StoreHours(tenantId, storeId, 2);
        today.update(LocalTime.of(10, 0), LocalTime.of(22, 0), false);
        when(settings.findByStoreId(storeId)).thenReturn(Optional.of(new StoreSettings(tenantId, storeId)));
        when(hours.findByStoreIdOrderByWeekday(storeId)).thenReturn(List.of(today));
        when(stores.zoneOf(storeId)).thenReturn(ZoneId.of("UTC"));

        assertThat(service.isOpenNow()).isTrue();
    }

    @Test
    void isOpenNowFechaQuandoNaoAceitaPedidos() {
        StoreSettings row = new StoreSettings(tenantId, storeId);
        row.setAcceptingOrders(false);
        when(settings.findByStoreId(storeId)).thenReturn(Optional.of(row));

        assertThat(service.isOpenNow()).isFalse();
    }

    @Test
    void setAcceptingOrdersAtualizaFlagEVersao() {
        StoreSettings row = new StoreSettings(tenantId, storeId);
        ReflectionTestUtils.setField(row, "version", 1L);
        when(settings.findByStoreId(storeId)).thenReturn(Optional.of(row));
        when(settings.saveAndFlush(row)).thenReturn(row);

        var response = service.setAcceptingOrders(new AcceptingOrdersRequest(false, 1L));

        assertThat(row.isAcceptingOrders()).isFalse();
        assertThat(response.acceptingOrders()).isFalse();
        assertThat(response.open()).isFalse();
    }

    @Test
    void updateSettingsGravaTemaDaVitrine() {
        StoreSettings row = new StoreSettings(tenantId, storeId);
        ReflectionTestUtils.setField(row, "version", 0L);
        when(settings.findByStoreId(storeId)).thenReturn(Optional.of(row));
        when(settings.saveAndFlush(row)).thenReturn(row);
        when(hours.findByStoreIdOrderByWeekday(storeId)).thenReturn(List.of());

        var response = service.updateSettings(new DeliverySettingsRequest(true, true, BigDecimal.ZERO, 30,
                BigDecimal.ZERO, StockDeductOn.DELIVER, true, StorefrontTheme.DARK, 0L));

        assertThat(row.getStorefrontTheme()).isEqualTo(StorefrontTheme.DARK);
        assertThat(response.storefrontTheme()).isEqualTo(StorefrontTheme.DARK);
    }

    @Test
    void deleteCourierRemovesWhenUnusedAndRefusesWhenDispatched() {
        Courier courier = new Courier(tenantId, storeId, "Ana", "11988887777", true);
        when(couriers.findByIdAndStoreId(courier.getId(), storeId)).thenReturn(java.util.Optional.of(courier));
        when(orders.existsByStoreIdAndCourierId(storeId, courier.getId())).thenReturn(false);
        service.deleteCourier(courier.getId());
        verify(couriers).delete(courier);

        when(orders.existsByStoreIdAndCourierId(storeId, courier.getId())).thenReturn(true);
        assertThatThrownBy(() -> service.deleteCourier(courier.getId())).isInstanceOf(BusinessRuleException.class);
    }

    @Test
    void deleteZoneAndCouponFollowTheSameUsageRule() {
        DeliveryZone zone = new DeliveryZone(tenantId, storeId, "Centro", new BigDecimal("5.00"), BigDecimal.ZERO, 40,
                "01310", true, 0);
        when(zones.findByIdAndStoreId(zone.getId(), storeId)).thenReturn(java.util.Optional.of(zone));
        when(orders.existsByStoreIdAndZoneId(storeId, zone.getId())).thenReturn(true);
        assertThatThrownBy(() -> service.deleteZone(zone.getId())).isInstanceOf(BusinessRuleException.class);
        verify(zones, never()).delete(zone);

        Coupon coupon = new Coupon(tenantId, storeId, "OFF10", CouponKind.PERCENT, new BigDecimal("10.00"),
                BigDecimal.ZERO, true, null, null);
        when(coupons.findByIdAndStoreId(coupon.getId(), storeId)).thenReturn(java.util.Optional.of(coupon));
        when(orders.existsByStoreIdAndCouponId(storeId, coupon.getId())).thenReturn(false);
        service.deleteCoupon(coupon.getId());
        verify(coupons).delete(coupon);
    }

    @Test
    void createCouponRejectsPercentAboveOneHundred() {
        CouponRequest request = new CouponRequest("OFF", CouponKind.PERCENT, new BigDecimal("101.00"), BigDecimal.ZERO,
                true, null, null, null);
        assertThatThrownBy(() -> service.createCoupon(request)).isInstanceOf(BusinessRuleException.class);
    }
}
