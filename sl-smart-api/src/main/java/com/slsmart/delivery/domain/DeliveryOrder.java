package com.slsmart.delivery.domain;

import com.slsmart.cash.domain.CashSession;
import com.slsmart.sales.domain.PaymentKind;
import com.slsmart.shared.domain.AuditableEntity;
import com.slsmart.shared.exception.BusinessRuleException;
import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.OneToMany;
import jakarta.persistence.OrderBy;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.TenantId;

@Entity
@Table(name = "delivery_order")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class DeliveryOrder extends AuditableEntity {

    @TenantId
    @Column(name = "tenant_id", nullable = false, updatable = false)
    private UUID tenantId;

    @Column(name = "store_id", nullable = false, updatable = false)
    private UUID storeId;

    @Column(name = "tab_id", nullable = false, updatable = false)
    private UUID tabId;

    @Column(nullable = false, updatable = false)
    private String number;

    @Column(name = "tracking_code", nullable = false, updatable = false)
    private String trackingCode;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private DeliveryStatus status;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private FulfillmentType fulfillment;

    @Column(name = "customer_name", nullable = false)
    private String customerName;

    @Column(name = "customer_phone", nullable = false)
    private String customerPhone;

    @Column(name = "customer_document")
    private String customerDocument;

    @Column(name = "zip_code")
    private String zipCode;

    private String street;

    @Column(name = "address_number")
    private String addressNumber;

    private String complement;

    private String district;

    private String city;

    private String state;

    @Column(name = "zone_id")
    private UUID zoneId;

    @Column(name = "courier_id")
    private UUID courierId;

    @Column(name = "coupon_id")
    private UUID couponId;

    @Column(nullable = false)
    private BigDecimal subtotal;

    @Column(name = "discount_amount", nullable = false)
    private BigDecimal discountAmount;

    @Column(name = "delivery_fee", nullable = false)
    private BigDecimal deliveryFee;

    @Column(name = "service_fee", nullable = false)
    private BigDecimal serviceFee;

    @Column(nullable = false)
    private BigDecimal total;

    @Enumerated(EnumType.STRING)
    @Column(name = "payment_kind", nullable = false)
    private PaymentKind paymentKind;

    @Column(name = "payment_amount")
    private BigDecimal paymentAmount;

    @Enumerated(EnumType.STRING)
    @Column(name = "payment_kind_2")
    private PaymentKind paymentKind2;

    @Column(name = "payment_amount_2")
    private BigDecimal paymentAmount2;

    @Column(name = "change_for")
    private BigDecimal changeFor;

    @Column(name = "loyalty_points_redeemed", nullable = false)
    private int loyaltyPointsRedeemed;

    private String notes;

    @Column(name = "adult_confirmed", nullable = false)
    private boolean adultConfirmed;

    @Enumerated(EnumType.STRING)
    @Column(name = "stock_state", nullable = false)
    private DeliveryStockState stockState;

    @Column(name = "sale_id")
    private UUID saleId;

    @Column(name = "reject_reason")
    private String rejectReason;

    @Column(name = "accepted_at")
    private Instant acceptedAt;

    @Column(name = "dispatched_at")
    private Instant dispatchedAt;

    @Column(name = "delivered_at")
    private Instant deliveredAt;

    @Column(name = "cancelled_at")
    private Instant cancelledAt;

    @OneToMany(mappedBy = "order", cascade = CascadeType.ALL, orphanRemoval = true)
    @OrderBy("sortOrder")
    private List<DeliveryOrderItem> items = new ArrayList<>();

    @SuppressWarnings("java:S107")
    public DeliveryOrder(UUID tenantId, UUID storeId, UUID tabId, String number, String trackingCode,
                         FulfillmentType fulfillment, String customerName, String customerPhone, String document,
                         PaymentKind paymentKind, boolean adultConfirmed, String notes) {
        this.tenantId = tenantId;
        this.storeId = storeId;
        this.tabId = tabId;
        this.number = number;
        this.trackingCode = trackingCode;
        this.status = DeliveryStatus.NEW;
        this.fulfillment = fulfillment;
        this.customerName = customerName;
        this.customerPhone = customerPhone;
        this.customerDocument = document;
        this.paymentKind = paymentKind;
        this.adultConfirmed = adultConfirmed;
        this.notes = notes;
        this.stockState = DeliveryStockState.RESERVED;
        this.subtotal = BigDecimal.ZERO.setScale(2);
        this.discountAmount = BigDecimal.ZERO.setScale(2);
        this.deliveryFee = BigDecimal.ZERO.setScale(2);
        this.serviceFee = BigDecimal.ZERO.setScale(2);
        this.total = BigDecimal.ZERO.setScale(2);
        this.loyaltyPointsRedeemed = 0;
    }

    public void applyLoyaltyRedeem(int points) {
        if (points < 0) {
            throw new BusinessRuleException("Pontos de resgate inválidos.");
        }
        this.loyaltyPointsRedeemed = points;
    }

    public DeliveryOrderItem addItem(UUID tabItemId, UUID variantId, UUID productId, String displayName,
                                     BigDecimal quantity, BigDecimal unitPrice, BigDecimal addonTotal,
                                     BigDecimal lineTotal, String notes, boolean sendToKitchen) {
        DeliveryOrderItem item = new DeliveryOrderItem(this, tabItemId, variantId, productId, displayName, quantity,
                unitPrice, addonTotal, lineTotal, notes, sendToKitchen, items.size());
        items.add(item);
        return item;
    }

    public void applyTotals(BigDecimal subtotal, BigDecimal discount, BigDecimal deliveryFee, BigDecimal serviceFee) {
        this.subtotal = CashSession.money(subtotal);
        this.discountAmount = CashSession.money(discount);
        this.deliveryFee = CashSession.money(deliveryFee);
        this.serviceFee = CashSession.money(serviceFee);
        this.total = this.subtotal.subtract(this.discountAmount).add(this.deliveryFee).add(this.serviceFee);
        if (this.total.compareTo(BigDecimal.ZERO) < 0) {
            this.total = BigDecimal.ZERO.setScale(2);
        }
    }

    public void address(String zip, String street, String number, String complement, String district, String city,
                        String state, UUID zoneId) {
        this.zipCode = zip;
        this.street = street;
        this.addressNumber = number;
        this.complement = complement;
        this.district = district;
        this.city = city;
        this.state = state;
        this.zoneId = zoneId;
    }

    public void setCoupon(UUID couponId) {
        this.couponId = couponId;
    }

    /** Intenção do cliente no checkout: 1 ou 2 meios e, se dinheiro, valor para troco. */
    public void applyPaymentIntent(PaymentKind primaryKind, BigDecimal primaryAmount, PaymentKind secondaryKind,
                                   BigDecimal secondaryAmount, BigDecimal changeFor) {
        this.paymentKind = primaryKind;
        this.paymentAmount = primaryAmount == null ? null : CashSession.money(primaryAmount);
        this.paymentKind2 = secondaryKind;
        this.paymentAmount2 = secondaryAmount == null ? null : CashSession.money(secondaryAmount);
        this.changeFor = changeFor == null ? null : CashSession.money(changeFor);
        touch();
    }

    public BigDecimal primaryPaymentAmount() {
        return paymentAmount != null ? paymentAmount : total;
    }

    public boolean hasSplitPayment() {
        return paymentKind2 != null;
    }

    public void transition(DeliveryStatus next, Instant at, String reason) {
        this.status = next;
        this.rejectReason = reason;
        if (next == DeliveryStatus.ACCEPTED) {
            this.acceptedAt = at;
        } else if (next == DeliveryStatus.DISPATCHED) {
            this.dispatchedAt = at;
        } else if (next == DeliveryStatus.DELIVERED) {
            this.deliveredAt = at;
        } else if (next == DeliveryStatus.REJECTED || next == DeliveryStatus.CANCELLED) {
            this.cancelledAt = at;
        }
        touch();
    }

    /** Volta uma etapa sem mexer em motivo de recusa, venda ou estoque; ao sair do despacho, solta o entregador. */
    public void stepBack(DeliveryStatus previous) {
        if (status == DeliveryStatus.DISPATCHED) {
            this.dispatchedAt = null;
            this.courierId = null;
        }
        this.status = previous;
        touch();
    }

    public void assignCourier(UUID courierId) {
        this.courierId = courierId;
        touch();
    }

    public void markConsumed() {
        this.stockState = DeliveryStockState.CONSUMED;
        touch();
    }

    public void markReleased() {
        this.stockState = DeliveryStockState.RELEASED;
        touch();
    }

    public void linkSale(UUID saleId) {
        this.saleId = saleId;
        touch();
    }

    public void ensureOpen() {
        if (!status.open()) {
            throw new BusinessRuleException("O pedido já foi encerrado.");
        }
    }

    public String addressLine() {
        if (fulfillment == FulfillmentType.PICKUP) {
            return "Retirada no local";
        }
        StringBuilder line = new StringBuilder();
        if (street != null) {
            line.append(street);
        }
        if (addressNumber != null) {
            line.append(", ").append(addressNumber);
        }
        if (district != null) {
            line.append(" — ").append(district);
        }
        if (city != null) {
            line.append(", ").append(city);
        }
        if (state != null) {
            line.append('/').append(state);
        }
        return line.toString();
    }
}
