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
@Table(name = "stock_transfer_item")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class StockTransferItem {

    @Id
    private UUID id;

    @TenantId
    @Column(name = "tenant_id", nullable = false, updatable = false)
    private UUID tenantId;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "transfer_id", nullable = false, updatable = false)
    private StockTransfer transfer;

    @Column(name = "variant_id", nullable = false, updatable = false)
    private UUID variantId;

    @Column(nullable = false, updatable = false)
    private BigDecimal quantity;

    @Column(name = "lot_id", updatable = false)
    private UUID lotId;

    StockTransferItem(StockTransfer transfer, UUID variantId, BigDecimal quantity, UUID lotId) {
        this.id = UUID.randomUUID();
        this.tenantId = transfer.getTenantId();
        this.transfer = transfer;
        this.variantId = variantId;
        this.quantity = quantity;
        this.lotId = lotId;
    }
}
