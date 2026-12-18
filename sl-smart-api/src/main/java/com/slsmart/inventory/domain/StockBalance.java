package com.slsmart.inventory.domain;

import com.slsmart.shared.domain.AuditableEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.UUID;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.TenantId;

@Entity
@Table(name = "stock_balance")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class StockBalance extends AuditableEntity {

    public static final int QTY_SCALE = 3;
    public static final int MONEY_SCALE = 2;

    @TenantId
    @Column(name = "tenant_id", nullable = false, updatable = false)
    private UUID tenantId;

    @Column(name = "store_id", nullable = false, updatable = false)
    private UUID storeId;

    @Column(name = "variant_id", nullable = false, updatable = false)
    private UUID variantId;

    @Column(nullable = false)
    private BigDecimal quantity;

    @Column(name = "reserved_quantity", nullable = false)
    private BigDecimal reservedQuantity;

    @Column(name = "avg_cost", nullable = false)
    private BigDecimal avgCost;

    public StockBalance(UUID tenantId, UUID storeId, UUID variantId) {
        this.tenantId = tenantId;
        this.storeId = storeId;
        this.variantId = variantId;
        this.quantity = BigDecimal.ZERO.setScale(QTY_SCALE);
        this.reservedQuantity = BigDecimal.ZERO.setScale(QTY_SCALE);
        this.avgCost = BigDecimal.ZERO.setScale(MONEY_SCALE);
    }

    public BigDecimal available() {
        return quantity.subtract(reservedQuantity);
    }

    public void applyInbound(BigDecimal qty, BigDecimal unitCost) {
        BigDecimal incoming = qty.setScale(QTY_SCALE, RoundingMode.HALF_UP);
        if (unitCost != null) {
            BigDecimal cost = unitCost.setScale(MONEY_SCALE, RoundingMode.HALF_UP);
            // Saldo zerado ou negativo (venda com insumo insuficiente, D-126): o custo da entrada vira a média.
            if (quantity.compareTo(BigDecimal.ZERO) <= 0) {
                avgCost = cost;
            } else {
                avgCost = quantity.multiply(avgCost).add(incoming.multiply(cost))
                        .divide(quantity.add(incoming), MONEY_SCALE, RoundingMode.HALF_UP);
            }
        }
        quantity = quantity.add(incoming);
    }

    public void applyOutbound(BigDecimal qty) {
        quantity = quantity.subtract(qty.setScale(QTY_SCALE, RoundingMode.HALF_UP));
    }
}
