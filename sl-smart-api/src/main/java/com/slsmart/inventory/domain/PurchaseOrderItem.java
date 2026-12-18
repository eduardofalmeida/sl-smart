package com.slsmart.inventory.domain;

import com.slsmart.catalog.domain.MeasureUnit;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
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

    /** Embalagem do pedido (D-126); nula quando quantidade e custo já estão na unidade de estoque. */
    @Enumerated(EnumType.STRING)
    @Column(name = "purchase_unit", length = 3)
    private MeasureUnit purchaseUnit;

    @Column(name = "purchase_factor", nullable = false)
    private BigDecimal purchaseFactor;

    PurchaseOrderItem(PurchaseOrder order, UUID variantId, BigDecimal quantity, BigDecimal unitCost,
                      MeasureUnit purchaseUnit, BigDecimal purchaseFactor) {
        this.id = UUID.randomUUID();
        this.tenantId = order.getTenantId();
        this.order = order;
        this.variantId = variantId;
        this.quantity = quantity;
        this.unitCost = unitCost;
        this.purchaseUnit = purchaseUnit;
        this.purchaseFactor = purchaseUnit == null ? BigDecimal.ONE : purchaseFactor;
        this.receivedQuantity = BigDecimal.ZERO.setScale(StockBalance.QTY_SCALE);
    }

    public BigDecimal remaining() {
        return quantity.subtract(receivedQuantity);
    }

    /** Quantidade na unidade de estoque para {@code qty} unidades do pedido. */
    public BigDecimal stockQuantity(BigDecimal qty) {
        return qty.multiply(purchaseFactor).setScale(StockBalance.QTY_SCALE, RoundingMode.HALF_UP);
    }

    /** Custo de uma unidade de estoque: o custo da embalagem dividido pelo fator. */
    public BigDecimal stockUnitCost() {
        return unitCost.divide(purchaseFactor, 2, RoundingMode.HALF_UP);
    }

    public void receive(BigDecimal qty) {
        receivedQuantity = receivedQuantity.add(qty.setScale(StockBalance.QTY_SCALE, RoundingMode.HALF_UP));
    }
}
