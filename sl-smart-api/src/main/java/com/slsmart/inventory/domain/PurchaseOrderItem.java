package com.slsmart.inventory.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.UUID;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.TenantId;

@Entity
@Table(name = "purchase_order_item")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class PurchaseOrderItem {

    @Id
    private UUID id;

    @TenantId
    @Column(name = "tenant_id", nullable = false, updatable = false)
    private UUID tenantId;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "order_id", nullable = false, updatable = false)
    private PurchaseOrder order;

    @Column(name = "variant_id", nullable = false, updatable = false)
    private UUID variantId;

    @Column(nullable = false)
    private BigDecimal quantity;

    @Column(name = "unit_cost", nullable = false)
    private BigDecimal unitCost;

    @Column(name = "received_quantity", nullable = false)
    private BigDecimal receivedQuantity;

    PurchaseOrderItem(PurchaseOrder order, UUID variantId, BigDecimal quantity, BigDecimal unitCost) {
        this.id = UUID.randomUUID();
        this.tenantId = order.getTenantId();
        this.order = order;
        this.variantId = variantId;
        this.quantity = quantity;
        this.unitCost = unitCost;
        this.receivedQuantity = BigDecimal.ZERO.setScale(StockBalance.QTY_SCALE);
    }

    public BigDecimal remaining() {
        return quantity.subtract(receivedQuantity);
    }

    public void receive(BigDecimal qty) {
        receivedQuantity = receivedQuantity.add(qty.setScale(StockBalance.QTY_SCALE, RoundingMode.HALF_UP));
    }
}
