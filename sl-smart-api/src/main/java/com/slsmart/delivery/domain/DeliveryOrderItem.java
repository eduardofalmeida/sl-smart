package com.slsmart.delivery.domain;

import com.slsmart.cash.domain.CashSession;
import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.OneToMany;
import jakarta.persistence.OrderBy;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.TenantId;

@Entity
@Table(name = "delivery_order_item")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class DeliveryOrderItem {

    @Id
    private UUID id;

    @TenantId
    @Column(name = "tenant_id", nullable = false, updatable = false)
    private UUID tenantId;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "order_id", nullable = false)
    private DeliveryOrder order;

    @Column(name = "tab_item_id")
    private UUID tabItemId;

    @Column(name = "variant_id", nullable = false, updatable = false)
    private UUID variantId;

    @Column(name = "product_id", nullable = false, updatable = false)
    private UUID productId;

    @Column(name = "display_name", nullable = false)
    private String displayName;

    @Column(nullable = false)
    private BigDecimal quantity;

    @Column(name = "unit_price", nullable = false)
    private BigDecimal unitPrice;

    @Column(name = "addon_total", nullable = false)
    private BigDecimal addonTotal;

    @Column(name = "line_total", nullable = false)
    private BigDecimal lineTotal;

    private String notes;

    @Column(name = "send_to_kitchen", nullable = false)
    private boolean sendToKitchen;

    @Column(name = "sort_order", nullable = false)
    private int sortOrder;

    @OneToMany(mappedBy = "item", cascade = CascadeType.ALL, orphanRemoval = true)
    @OrderBy("sortOrder")
    private List<DeliveryOrderItemAddon> addons = new ArrayList<>();

    @SuppressWarnings("java:S107")
    DeliveryOrderItem(DeliveryOrder order, UUID tabItemId, UUID variantId, UUID productId, String displayName,
                      BigDecimal quantity, BigDecimal unitPrice, BigDecimal addonTotal, BigDecimal lineTotal,
                      String notes, boolean sendToKitchen, int sortOrder) {
        this.id = UUID.randomUUID();
        this.tenantId = order.getTenantId();
        this.order = order;
        this.tabItemId = tabItemId;
        this.variantId = variantId;
        this.productId = productId;
        this.displayName = displayName;
        this.quantity = quantity.setScale(3, RoundingMode.HALF_UP);
        this.unitPrice = CashSession.money(unitPrice);
        this.addonTotal = CashSession.money(addonTotal);
        this.lineTotal = CashSession.money(lineTotal);
        this.notes = notes;
        this.sendToKitchen = sendToKitchen;
        this.sortOrder = sortOrder;
    }

    public void addAddon(UUID addonId, String name, BigDecimal price) {
        addons.add(new DeliveryOrderItemAddon(this, addonId, name, CashSession.money(price), addons.size()));
    }
}
