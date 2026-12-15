package com.slsmart.delivery.service;

import com.slsmart.delivery.domain.Coupon;
import com.slsmart.delivery.domain.CouponKind;
import com.slsmart.delivery.domain.Courier;
import com.slsmart.delivery.domain.DeliveryZone;
import com.slsmart.delivery.domain.StoreHours;
import com.slsmart.delivery.domain.StoreSettings;
import com.slsmart.delivery.dto.AcceptingOrdersRequest;
import com.slsmart.delivery.dto.CouponRequest;
import com.slsmart.delivery.dto.CourierRequest;
import com.slsmart.delivery.dto.DeliveryResponses;
import com.slsmart.delivery.dto.DeliverySettingsRequest;
import com.slsmart.delivery.dto.DeliveryZoneRequest;
import com.slsmart.delivery.dto.StoreHoursUpdateRequest;
import com.slsmart.delivery.repository.CouponRepository;
import com.slsmart.delivery.repository.CourierRepository;
import com.slsmart.delivery.repository.DeliveryOrderRepository;
import com.slsmart.delivery.repository.DeliveryZoneRepository;
import com.slsmart.delivery.repository.StoreHoursRepository;
import com.slsmart.delivery.repository.StoreSettingsRepository;
import com.slsmart.shared.domain.Versions;
import com.slsmart.shared.exception.ApiException;
import com.slsmart.shared.exception.BusinessRuleException;
import com.slsmart.shared.exception.ErrorCode;
import com.slsmart.shared.exception.ErrorDetail;
import com.slsmart.shared.tenant.CrossTenantGuard;
import com.slsmart.shared.tenant.StoreContext;
import com.slsmart.shared.tenant.TenantContext;
import com.slsmart.shared.validation.Normalizers;
import com.slsmart.tenant.service.StoreService;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.DayOfWeek;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class DeliverySettingsService {

    private final StoreSettingsRepository settings;
    private final StoreHoursRepository hours;
    private final DeliveryZoneRepository zones;
    private final CourierRepository couriers;
    private final CouponRepository coupons;
    private final DeliveryOrderRepository orders;
    private final StoreService stores;
    private final CrossTenantGuard crossTenantGuard;
    private final Clock clock;

    public DeliverySettingsService(StoreSettingsRepository settings, StoreHoursRepository hours,
                                   DeliveryZoneRepository zones, CourierRepository couriers, CouponRepository coupons,
                                   DeliveryOrderRepository orders, StoreService stores, CrossTenantGuard crossTenantGuard,
                                   Clock clock) {
        this.settings = settings;
        this.hours = hours;
        this.zones = zones;
        this.couriers = couriers;
        this.coupons = coupons;
        this.orders = orders;
        this.stores = stores;
        this.crossTenantGuard = crossTenantGuard;
        this.clock = clock;
    }

    @Transactional
    public StoreSettings requireSettings() {
        UUID storeId = StoreContext.requireStoreId();
        return settings.findByStoreId(storeId).orElseGet(() ->
                settings.saveAndFlush(new StoreSettings(TenantContext.requireTenantId(), storeId)));
    }

    @Transactional
    public DeliveryResponses.Settings getSettings() {
        return toSettings(requireSettings());
    }

    @Transactional
    public DeliveryResponses.Settings updateSettings(DeliverySettingsRequest request) {
        StoreSettings row = requireSettings();
        Versions.ensure(row, request.version());
        row.update(request.deliveryEnabled(), request.pickupEnabled(), request.minOrderAmount(), request.prepMinutes(),
                request.serviceFee(), request.stockDeductOn(), request.requireAdult(), request.storefrontTheme());
        return toSettings(settings.saveAndFlush(row));
    }

    @Transactional
    public DeliveryResponses.Settings setAcceptingOrders(AcceptingOrdersRequest request) {
        StoreSettings row = requireSettings();
        Versions.ensure(row, request.version());
        row.setAcceptingOrders(request.acceptingOrders());
        return toSettings(settings.saveAndFlush(row));
    }

    @Transactional
    public List<DeliveryResponses.Hours> listHours() {
        UUID storeId = StoreContext.requireStoreId();
        if (hours.findByStoreIdOrderByWeekday(storeId).isEmpty()) {
            UUID tenantId = TenantContext.requireTenantId();
            for (int day = 1; day <= 7; day++) {
                StoreHours row = new StoreHours(tenantId, storeId, day);
                row.update(LocalTime.of(10, 0), LocalTime.of(22, 0), false);
                hours.save(row);
            }
            hours.flush();
        }
        return hours.findByStoreIdOrderByWeekday(storeId).stream()
                .map(DeliveryResponses::hours).toList();
    }

    @Transactional
    public List<DeliveryResponses.Hours> updateHours(StoreHoursUpdateRequest request) {
        UUID storeId = StoreContext.requireStoreId();
        UUID tenantId = TenantContext.requireTenantId();
        for (StoreHoursUpdateRequest.Day day : request.days()) {
            StoreHours row = hours.findByStoreIdAndWeekday(storeId, day.weekday())
                    .orElseGet(() -> new StoreHours(tenantId, storeId, day.weekday()));
            if (row.getVersion() != null && day.version() != null) {
                Versions.ensure(row, day.version());
            }
            if (!day.closed() && (day.openTime() == null || day.closeTime() == null)) {
                throw new BusinessRuleException("Informe abertura e fechamento do dia " + day.weekday() + ".");
            }
            row.update(day.openTime(), day.closeTime(), day.closed());
            hours.save(row);
        }
        return listHours();
    }

    @Transactional(readOnly = true)
    public boolean isOpenNow() {
        UUID storeId = StoreContext.requireStoreId();
        boolean accepting = settings.findByStoreId(storeId).map(StoreSettings::isAcceptingOrders).orElse(true);
        if (!accepting) {
            return false;
        }
        List<StoreHours> rows = hours.findByStoreIdOrderByWeekday(storeId);
        if (rows.isEmpty()) {
            return true;
        }
        LocalDateTime local = LocalDateTime.ofInstant(clock.instant(), stores.zoneOf(storeId));
        int weekday = local.getDayOfWeek().getValue();
        LocalTime now = local.toLocalTime();
        StoreHours today = rows.stream().filter(row -> row.getWeekday() == weekday).findFirst().orElse(null);
        if (today == null || today.isClosed() || today.getOpenTime() == null || today.getCloseTime() == null) {
            return spansOvernight(rows, local.getDayOfWeek().minus(1), now);
        }
        if (!today.getCloseTime().isAfter(today.getOpenTime())) {
            return !now.isBefore(today.getOpenTime()) || now.isBefore(today.getCloseTime());
        }
        return !now.isBefore(today.getOpenTime()) && now.isBefore(today.getCloseTime());
    }

    private DeliveryResponses.Settings toSettings(StoreSettings row) {
        return DeliveryResponses.settings(row, isOpenNow());
    }

    private boolean spansOvernight(List<StoreHours> rows, DayOfWeek previous, LocalTime now) {
        StoreHours yesterday = rows.stream().filter(row -> row.getWeekday() == previous.getValue()).findFirst()
                .orElse(null);
        return yesterday != null && !yesterday.isClosed() && yesterday.getOpenTime() != null
                && yesterday.getCloseTime() != null
                && !yesterday.getCloseTime().isAfter(yesterday.getOpenTime())
                && now.isBefore(yesterday.getCloseTime());
    }

    @Transactional
    public List<DeliveryResponses.Zone> listZones() {
        return zones.findByStoreIdOrderBySortOrderAscNameAsc(StoreContext.requireStoreId()).stream()
                .map(DeliveryResponses::zone).toList();
    }

    @Transactional
    public DeliveryResponses.Zone createZone(DeliveryZoneRequest request) {
        UUID storeId = StoreContext.requireStoreId();
        String name = request.name().trim();
        if (zones.existsByStoreIdAndNameIgnoreCase(storeId, name)) {
            throw duplicate("name", "Já existe uma zona com este nome.");
        }
        DeliveryZone saved = zones.saveAndFlush(new DeliveryZone(TenantContext.requireTenantId(), storeId, name,
                request.fee(), request.minOrderAmount(), request.etaMinutes(), request.postalPrefixes(),
                request.active(), request.sortOrder()));
        return DeliveryResponses.zone(saved);
    }

    @Transactional
    public DeliveryResponses.Zone updateZone(UUID id, DeliveryZoneRequest request) {
        DeliveryZone zone = zones.findByIdAndStoreId(id, StoreContext.requireStoreId())
                .orElseThrow(() -> crossTenantGuard.notFound("DELIVERY_ZONE", id, "Zona de entrega"));
        Versions.ensure(zone, request.version());
        if (zones.existsByStoreIdAndNameIgnoreCaseAndIdNot(zone.getStoreId(), request.name().trim(), id)) {
            throw duplicate("name", "Já existe uma zona com este nome.");
        }
        zone.update(request.name(), request.fee(), request.minOrderAmount(), request.etaMinutes(),
                request.postalPrefixes(), request.active(), request.sortOrder());
        return DeliveryResponses.zone(zones.saveAndFlush(zone));
    }

    @Transactional
    public void deleteZone(UUID id) {
        UUID storeId = StoreContext.requireStoreId();
        DeliveryZone zone = zones.findByIdAndStoreId(id, storeId)
                .orElseThrow(() -> crossTenantGuard.notFound("DELIVERY_ZONE", id, "Zona de entrega"));
        if (orders.existsByStoreIdAndZoneId(storeId, id)) {
            throw new BusinessRuleException("Esta zona já entrou em pedidos. Desative-a em vez de excluir.");
        }
        zones.delete(zone);
    }

    @Transactional
    public DeliveryZone matchZone(String zip) {
        return zones.findByStoreIdOrderBySortOrderAscNameAsc(StoreContext.requireStoreId()).stream()
                .filter(DeliveryZone::isActive)
                .filter(zone -> zone.matches(zip))
                .findFirst()
                .orElse(null);
    }

    @Transactional
    public List<DeliveryResponses.CourierRow> listCouriers() {
        return couriers.findByStoreIdOrderByNameAsc(StoreContext.requireStoreId()).stream()
                .map(DeliveryResponses::courier).toList();
    }

    @Transactional
    public DeliveryResponses.CourierRow createCourier(CourierRequest request) {
        UUID storeId = StoreContext.requireStoreId();
        if (couriers.existsByStoreIdAndNameIgnoreCase(storeId, request.name().trim())) {
            throw duplicate("name", "Já existe um entregador com este nome.");
        }
        Courier saved = couriers.saveAndFlush(new Courier(TenantContext.requireTenantId(), storeId, request.name(),
                request.phone(), request.active()));
        return DeliveryResponses.courier(saved);
    }

    @Transactional
    public DeliveryResponses.CourierRow updateCourier(UUID id, CourierRequest request) {
        Courier courier = couriers.findByIdAndStoreId(id, StoreContext.requireStoreId())
                .orElseThrow(() -> crossTenantGuard.notFound("COURIER", id, "Entregador"));
        Versions.ensure(courier, request.version());
        if (couriers.existsByStoreIdAndNameIgnoreCaseAndIdNot(courier.getStoreId(), request.name().trim(), id)) {
            throw duplicate("name", "Já existe um entregador com este nome.");
        }
        courier.update(request.name(), request.phone(), request.active());
        return DeliveryResponses.courier(couriers.saveAndFlush(courier));
    }

    @Transactional
    public void deleteCourier(UUID id) {
        UUID storeId = StoreContext.requireStoreId();
        Courier courier = couriers.findByIdAndStoreId(id, storeId)
                .orElseThrow(() -> crossTenantGuard.notFound("COURIER", id, "Entregador"));
        if (orders.existsByStoreIdAndCourierId(storeId, id)) {
            throw new BusinessRuleException("Este entregador já saiu em pedidos. Desative-o em vez de excluir.");
        }
        couriers.delete(courier);
    }

    @Transactional
    public Courier requireActiveCourier(UUID id) {
        Courier courier = couriers.findByIdAndStoreId(id, StoreContext.requireStoreId())
                .orElseThrow(() -> crossTenantGuard.notFound("COURIER", id, "Entregador"));
        if (!courier.isActive()) {
            throw new BusinessRuleException("O entregador está inativo.");
        }
        return courier;
    }

    @Transactional
    public List<DeliveryResponses.CouponRow> listCoupons() {
        return coupons.findByStoreIdOrderByCodeAsc(StoreContext.requireStoreId()).stream()
                .map(DeliveryResponses::coupon).toList();
    }

    @Transactional
    public DeliveryResponses.CouponRow createCoupon(CouponRequest request) {
        UUID storeId = StoreContext.requireStoreId();
        validateCoupon(request);
        String code = request.code().trim().toUpperCase(Locale.ROOT);
        if (coupons.findByStoreIdAndCodeIgnoreCase(storeId, code).isPresent()) {
            throw duplicate("code", "Já existe um cupom com este código.");
        }
        Coupon saved = coupons.saveAndFlush(new Coupon(TenantContext.requireTenantId(), storeId, code, request.kind(),
                request.amount(), request.minOrder(), request.active(), request.startsAt(), request.endsAt()));
        return DeliveryResponses.coupon(saved);
    }

    @Transactional
    public DeliveryResponses.CouponRow updateCoupon(UUID id, CouponRequest request) {
        Coupon coupon = coupons.findByIdAndStoreId(id, StoreContext.requireStoreId())
                .orElseThrow(() -> crossTenantGuard.notFound("COUPON", id, "Cupom"));
        Versions.ensure(coupon, request.version());
        validateCoupon(request);
        String code = request.code().trim().toUpperCase(Locale.ROOT);
        if (coupons.existsByStoreIdAndCodeIgnoreCaseAndIdNot(coupon.getStoreId(), code, id)) {
            throw duplicate("code", "Já existe um cupom com este código.");
        }
        coupon.update(code, request.kind(), request.amount(), request.minOrder(), request.active(), request.startsAt(),
                request.endsAt());
        return DeliveryResponses.coupon(coupons.saveAndFlush(coupon));
    }

    @Transactional
    public void deleteCoupon(UUID id) {
        UUID storeId = StoreContext.requireStoreId();
        Coupon coupon = coupons.findByIdAndStoreId(id, storeId)
                .orElseThrow(() -> crossTenantGuard.notFound("COUPON", id, "Cupom"));
        if (orders.existsByStoreIdAndCouponId(storeId, id)) {
            throw new BusinessRuleException("Este cupom já entrou em pedidos. Desative-o em vez de excluir.");
        }
        coupons.delete(coupon);
    }

    private static void validateCoupon(CouponRequest request) {
        if (request.kind() == CouponKind.PERCENT && request.amount().compareTo(new BigDecimal("100")) > 0) {
            throw new BusinessRuleException("O percentual do cupom não pode passar de 100.");
        }
        if (request.startsAt() != null && request.endsAt() != null && !request.endsAt().isAfter(request.startsAt())) {
            throw new BusinessRuleException("O fim da validade precisa ser depois do início.");
        }
    }

    @Transactional
    public Coupon requireCoupon(String code) {
        String normalized = Normalizers.text(code);
        if (normalized == null) {
            return null;
        }
        return coupons.findByStoreIdAndCodeIgnoreCase(StoreContext.requireStoreId(), normalized)
                .orElseThrow(() -> new BusinessRuleException("Cupom inválido."));
    }

    private static ApiException duplicate(String field, String message) {
        return new ApiException(ErrorCode.DUPLICATE_VALUE, message,
                List.of(new ErrorDetail(field, message, "Unique")));
    }
}
