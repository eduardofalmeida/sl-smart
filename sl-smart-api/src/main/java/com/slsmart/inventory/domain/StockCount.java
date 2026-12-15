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
@Table(name = "stock_count")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class StockCount extends AuditableEntity {

    @TenantId
    @Column(name = "tenant_id", nullable = false, updatable = false)
    private UUID tenantId;

    @Column(name = "store_id", nullable = false, updatable = false)
    private UUID storeId;

    @Column(nullable = false, updatable = false)
    private String number;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private CountStatus status;

    private String notes;

    @Column(name = "counted_at")
    private Instant countedAt;

    @OneToMany(mappedBy = "count", cascade = CascadeType.ALL, orphanRemoval = true)
    @OrderBy("id")
    private List<StockCountItem> items = new ArrayList<>();

    public StockCount(UUID tenantId, UUID storeId, String number, String notes) {
        this.tenantId = tenantId;
        this.storeId = storeId;
        this.number = number;
        this.status = CountStatus.DRAFT;
        this.notes = notes;
    }

    public void addItem(UUID variantId, BigDecimal expectedQuantity, BigDecimal countedQuantity) {
        items.add(new StockCountItem(this, variantId, expectedQuantity, countedQuantity));
    }

    public void replaceItems(List<StockCountItem> next) {
        items.clear();
        items.addAll(next);
    }

    public void updateDraft(String notes) {
        this.notes = notes;
    }

    public void apply(Instant at) {
        this.status = CountStatus.APPLIED;
        this.countedAt = at;
    }

    public void cancel() {
        this.status = CountStatus.CANCELLED;
    }

    public boolean draft() {
        return status == CountStatus.DRAFT;
    }
}
