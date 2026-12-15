package com.slsmart.inventory.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.util.UUID;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.TenantId;

@Entity
@Table(name = "stock_count_item")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class StockCountItem {

    @Id
    private UUID id;

    @TenantId
    @Column(name = "tenant_id", nullable = false, updatable = false)
    private UUID tenantId;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "count_id", nullable = false, updatable = false)
    private StockCount count;

    @Column(name = "variant_id", nullable = false, updatable = false)
    private UUID variantId;

    @Column(name = "expected_quantity", nullable = false)
    private BigDecimal expectedQuantity;

    @Column(name = "counted_quantity")
    private BigDecimal countedQuantity;

    public StockCountItem(StockCount count, UUID variantId, BigDecimal expectedQuantity, BigDecimal countedQuantity) {
        this.id = UUID.randomUUID();
        this.tenantId = count.getTenantId();
        this.count = count;
        this.variantId = variantId;
        this.expectedQuantity = expectedQuantity;
        this.countedQuantity = countedQuantity;
    }

    public void setCountedQuantity(BigDecimal countedQuantity) {
        this.countedQuantity = countedQuantity;
    }
}
