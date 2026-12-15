package com.slsmart.inventory.domain;

import com.slsmart.shared.domain.AuditableEntity;
import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.OneToMany;
import jakarta.persistence.OrderBy;
import jakarta.persistence.Table;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.TenantId;

@Entity
@Table(name = "stock_transfer")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class StockTransfer extends AuditableEntity {

    @TenantId
    @Column(name = "tenant_id", nullable = false, updatable = false)
    private UUID tenantId;

    @Column(nullable = false, updatable = false)
    private String number;

    @Column(name = "origin_store_id", nullable = false, updatable = false)
    private UUID originStoreId;

    @Column(name = "destination_store_id", nullable = false, updatable = false)
    private UUID destinationStoreId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private TransferStatus status;

    private String notes;

    @OneToMany(mappedBy = "transfer", cascade = CascadeType.ALL, orphanRemoval = true)
    @OrderBy("id")
    private List<StockTransferItem> items = new ArrayList<>();

    public StockTransfer(UUID tenantId, String number, UUID originStoreId, UUID destinationStoreId, String notes) {
        this.tenantId = tenantId;
        this.number = number;
        this.originStoreId = originStoreId;
        this.destinationStoreId = destinationStoreId;
        this.status = TransferStatus.IN_TRANSIT;
        this.notes = notes;
    }

    public void addItem(UUID variantId, java.math.BigDecimal quantity, UUID lotId) {
        items.add(new StockTransferItem(this, variantId, quantity, lotId));
    }

    public void receive() {
        this.status = TransferStatus.RECEIVED;
    }

    public void cancel() {
        this.status = TransferStatus.CANCELLED;
    }

    public boolean inTransit() {
        return status == TransferStatus.IN_TRANSIT;
    }
}
