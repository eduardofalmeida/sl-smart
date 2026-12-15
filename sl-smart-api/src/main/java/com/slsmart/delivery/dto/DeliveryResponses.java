package com.slsmart.delivery.dto;

import com.slsmart.catalog.dto.AddonGroupResponse;
import com.slsmart.catalog.dto.StoreItem;
import com.slsmart.delivery.domain.Coupon;
import com.slsmart.delivery.domain.CouponKind;
import com.slsmart.delivery.domain.Courier;
import com.slsmart.delivery.domain.DeliveryOrder;
import com.slsmart.delivery.domain.DeliveryOrderItem;
import com.slsmart.delivery.domain.DeliveryOrderItemAddon;
import com.slsmart.delivery.domain.DeliveryStatus;
import com.slsmart.delivery.domain.DeliveryStatusHistory;
import com.slsmart.delivery.domain.DeliveryStockState;
import com.slsmart.delivery.domain.DeliveryZone;
import com.slsmart.delivery.domain.FulfillmentType;
import com.slsmart.delivery.domain.StockDeductOn;
import com.slsmart.delivery.domain.StoreHours;
import com.slsmart.delivery.domain.StoreSettings;
import com.slsmart.delivery.domain.StorefrontTheme;
import com.slsmart.sales.domain.PaymentKind;
import com.slsmart.sales.dto.PaymentMethodResponse;
import com.slsmart.shared.domain.Address;
import com.slsmart.shared.dto.AddressDto;
import com.slsmart.tenant.domain.Store;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalTime;
import java.util.List;
import java.util.UUID;

public final class DeliveryResponses {

    private DeliveryResponses() {
    }

    public record PublicStore(
            String slug,
            String name,
            String type,
            String phone,
            String whatsapp,
            String timezone,
            String primaryColor,
            String logoUrl,
            boolean open,
            boolean deliveryEnabled,
            boolean pickupEnabled,
            BigDecimal minOrderAmount,
            int prepMinutes,
            BigDecimal serviceFee,
            boolean requireAdult,
            List<Hours> hours,
            AddressDto address,
            List<PaymentMethodResponse> paymentMethods,
            StorefrontTheme storefrontTheme) {
    }

    public record Hours(int weekday, LocalTime openTime, LocalTime closeTime, boolean closed) {
    }

    public record PublicMenu(PublicStore store, List<StoreItem> items, List<AddonGroupResponse> unused) {
    }

    public record PublicItem(StoreItem item, List<AddonGroupResponse> addonGroups) {
    }

    public record LoyaltyBalance(boolean enabled, int points, int reaisPerPoint) {
    }

    public record Quote(
            FulfillmentType fulfillment,
            boolean open,
            BigDecimal subtotal,
            BigDecimal discountAmount,
            BigDecimal deliveryFee,
            BigDecimal serviceFee,
            BigDecimal total,
            BigDecimal minOrderAmount,
            Integer etaMinutes,
            UUID zoneId,
            String zoneName) {
    }

    /** Resumo público da busca por telefone: situação, sem código de acesso. */
    public record OrderSummary(
            String number,
            DeliveryStatus status,
            FulfillmentType fulfillment,
            BigDecimal total,
            Instant createdAt) {
    }

    /** Acompanhamento público. Exige código e telefone. Sem documento nem endereço. */
    public record PublicTracking(
            String number,
            String trackingCode,
            DeliveryStatus status,
            FulfillmentType fulfillment,
            String customerName,
            BigDecimal subtotal,
            BigDecimal discountAmount,
            BigDecimal deliveryFee,
            BigDecimal serviceFee,
            BigDecimal total,
            PaymentKind paymentKind,
            BigDecimal changeFor,
            List<PaymentIntent> payments,
            String rejectReason,
            Instant createdAt,
            List<Item> items,
            List<History> history) {
    }

    public record Order(
            UUID id,
            String number,
            String trackingCode,
            DeliveryStatus status,
            FulfillmentType fulfillment,
            String customerName,
            String customerPhone,
            String customerDocument,
            String zipCode,
            String street,
            String addressNumber,
            String complement,
            String district,
            String city,
            String state,
            String addressLine,
            UUID zoneId,
            UUID courierId,
            UUID couponId,
            BigDecimal subtotal,
            BigDecimal discountAmount,
            BigDecimal deliveryFee,
            BigDecimal serviceFee,
            BigDecimal total,
            PaymentKind paymentKind,
            BigDecimal changeFor,
            List<PaymentIntent> payments,
            String notes,
            boolean adultConfirmed,
            DeliveryStockState stockState,
            UUID saleId,
            String rejectReason,
            Instant createdAt,
            Instant acceptedAt,
            Instant dispatchedAt,
            Instant deliveredAt,
            List<Item> items,
            List<History> history,
            Long version) {
    }

    public record PaymentIntent(PaymentKind kind, BigDecimal amount) {
    }

    public record Item(
            UUID id,
            UUID variantId,
            String displayName,
            BigDecimal quantity,
            BigDecimal unitPrice,
            BigDecimal addonTotal,
            BigDecimal lineTotal,
            String notes,
            boolean sendToKitchen,
            List<Addon> addons) {
    }

    public record Addon(UUID addonId, String name, BigDecimal price) {
    }

    public record History(DeliveryStatus fromStatus, DeliveryStatus toStatus, String notes, Instant createdAt) {
    }

    public record Settings(
            boolean acceptingOrders,
            boolean open,
            boolean deliveryEnabled,
            boolean pickupEnabled,
            BigDecimal minOrderAmount,
            int prepMinutes,
            BigDecimal serviceFee,
            StockDeductOn stockDeductOn,
            boolean requireAdult,
            StorefrontTheme storefrontTheme,
            Long version) {
    }

    public record Zone(
            UUID id,
            String name,
            BigDecimal fee,
            BigDecimal minOrderAmount,
            int etaMinutes,
            String postalPrefixes,
            boolean active,
            int sortOrder,
            Long version) {
    }

    public record CourierRow(UUID id, String name, String phone, boolean active, Long version) {
    }

    public record CouponRow(
            UUID id,
            String code,
            CouponKind kind,
            BigDecimal amount,
            BigDecimal minOrder,
            boolean active,
            Instant startsAt,
            Instant endsAt,
            Long version) {
    }

    public static AddressDto address(Address address) {
        if (address == null) {
            return null;
        }
        boolean empty = address.getStreet() == null && address.getNumber() == null && address.getDistrict() == null
                && address.getCity() == null && address.getState() == null && address.getZipCode() == null;
        if (empty) {
            return null;
        }
        return new AddressDto(address.getStreet(), address.getNumber(), address.getComplement(), address.getDistrict(),
                address.getCity(), address.getState(), address.getZipCode());
    }

    public static Hours hours(StoreHours row) {
        return new Hours(row.getWeekday(), row.getOpenTime(), row.getCloseTime(), row.isClosed());
    }

    public static Settings settings(StoreSettings row, boolean open) {
        return new Settings(row.isAcceptingOrders(), open, row.isDeliveryEnabled(), row.isPickupEnabled(),
                row.getMinOrderAmount(), row.getPrepMinutes(), row.getServiceFee(), row.getStockDeductOn(),
                row.isRequireAdult(), row.getStorefrontTheme(), row.getVersion());
    }

    public static Zone zone(DeliveryZone row) {
        return new Zone(row.getId(), row.getName(), row.getFee(), row.getMinOrderAmount(), row.getEtaMinutes(),
                row.getPostalPrefixes(), row.isActive(), row.getSortOrder(), row.getVersion());
    }

    public static CourierRow courier(Courier row) {
        return new CourierRow(row.getId(), row.getName(), row.getPhone(), row.isActive(), row.getVersion());
    }

    public static CouponRow coupon(Coupon row) {
        return new CouponRow(row.getId(), row.getCode(), row.getKind(), row.getAmount(), row.getMinOrder(),
                row.isActive(), row.getStartsAt(), row.getEndsAt(), row.getVersion());
    }

    public static Order order(DeliveryOrder row, List<DeliveryStatusHistory> history) {
        return new Order(row.getId(), row.getNumber(), row.getTrackingCode(), row.getStatus(), row.getFulfillment(),
                row.getCustomerName(), row.getCustomerPhone(), row.getCustomerDocument(), row.getZipCode(),
                row.getStreet(), row.getAddressNumber(), row.getComplement(), row.getDistrict(), row.getCity(),
                row.getState(), row.addressLine(), row.getZoneId(), row.getCourierId(), row.getCouponId(),
                row.getSubtotal(), row.getDiscountAmount(), row.getDeliveryFee(), row.getServiceFee(), row.getTotal(),
                row.getPaymentKind(), row.getChangeFor(), paymentIntents(row), row.getNotes(), row.isAdultConfirmed(),
                row.getStockState(), row.getSaleId(), row.getRejectReason(), row.getCreatedAt(), row.getAcceptedAt(),
                row.getDispatchedAt(), row.getDeliveredAt(),
                row.getItems().stream().map(DeliveryResponses::item).toList(),
                history.stream().map(h -> new History(h.getFromStatus(), h.getToStatus(), h.getNotes(),
                        h.getCreatedAt())).toList(),
                row.getVersion());
    }

    private static List<PaymentIntent> paymentIntents(DeliveryOrder row) {
        List<PaymentIntent> lines = new java.util.ArrayList<>();
        lines.add(new PaymentIntent(row.getPaymentKind(), row.primaryPaymentAmount()));
        if (row.getPaymentKind2() != null && row.getPaymentAmount2() != null) {
            lines.add(new PaymentIntent(row.getPaymentKind2(), row.getPaymentAmount2()));
        }
        return List.copyOf(lines);
    }

    public static Order publicOrder(DeliveryOrder row) {
        return order(row, List.of());
    }

    public static PublicTracking publicTracking(DeliveryOrder row, List<DeliveryStatusHistory> history) {
        return new PublicTracking(row.getNumber(), row.getTrackingCode(), row.getStatus(), row.getFulfillment(),
                row.getCustomerName(), row.getSubtotal(), row.getDiscountAmount(), row.getDeliveryFee(),
                row.getServiceFee(), row.getTotal(), row.getPaymentKind(), row.getChangeFor(), paymentIntents(row),
                row.getRejectReason(), row.getCreatedAt(),
                row.getItems().stream().map(item -> new Item(item.getId(), item.getVariantId(), item.getDisplayName(),
                        item.getQuantity(), item.getUnitPrice(), item.getAddonTotal(), item.getLineTotal(), null,
                        item.isSendToKitchen(), item.getAddons().stream().map(DeliveryResponses::addon).toList()))
                        .toList(),
                history.stream().map(step -> new History(step.getFromStatus(), step.getToStatus(), null,
                        step.getCreatedAt())).toList());
    }

    public static OrderSummary summary(DeliveryOrder row) {
        return new OrderSummary(row.getNumber(), row.getStatus(), row.getFulfillment(), row.getTotal(),
                row.getCreatedAt());
    }

    private static Item item(DeliveryOrderItem row) {
        return new Item(row.getId(), row.getVariantId(), row.getDisplayName(), row.getQuantity(), row.getUnitPrice(),
                row.getAddonTotal(), row.getLineTotal(), row.getNotes(), row.isSendToKitchen(),
                row.getAddons().stream().map(DeliveryResponses::addon).toList());
    }

    private static Addon addon(DeliveryOrderItemAddon row) {
        return new Addon(row.getAddonId(), row.getName(), row.getPrice());
    }

    public static String storeDisplay(Store store) {
        return store.getName();
    }
}
