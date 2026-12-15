package com.slsmart.inventory.domain;

import com.slsmart.shared.domain.AuditableEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.UUID;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.TenantId;

@Entity
@Table(name = "stock_lot")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class StockLot extends AuditableEntity {

    @TenantId
    @Column(name = "tenant_id", nullable = false, updatable = false)
    private UUID tenantId;

    @Column(name = "store_id", nullable = false, updatable = false)
    private UUID storeId;

    @Column(name = "variant_id", nullable = false, updatable = false)
    private UUID variantId;

    @Column(name = "lot_code", nullable = false)
    private String lotCode;

    @Column(name = "expiry_date")
    private LocalDate expiryDate;

    @Column(nullable = false)
    private BigDecimal quantity;

    public StockLot(UUID tenantId, UUID storeId, UUID variantId, String lotCode, LocalDate expiryDate) {
        this.tenantId = tenantId;
        this.storeId = storeId;
        this.variantId = variantId;
        this.lotCode = lotCode;
        this.expiryDate = expiryDate;
        this.quantity = BigDecimal.ZERO.setScale(StockBalance.QTY_SCALE);
    }

    public void add(BigDecimal qty) {
        quantity = quantity.add(qty.setScale(StockBalance.QTY_SCALE, RoundingMode.HALF_UP));
    }

    public void subtract(BigDecimal qty) {
        quantity = quantity.subtract(qty.setScale(StockBalance.QTY_SCALE, RoundingMode.HALF_UP));
    }
}
