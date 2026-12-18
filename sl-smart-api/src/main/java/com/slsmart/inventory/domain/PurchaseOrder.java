package com.slsmart.inventory.domain;

import com.slsmart.catalog.domain.MeasureUnit;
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
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.TenantId;

@Entity
@Table(name = "purchase_order")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class PurchaseOrder extends AuditableEntity {

    @TenantId
    @Column(name = "tenant_id", nullable = false, updatable = false)
    private UUID tenantId;

    @Column(name = "store_id", nullable = false, updatable = false)
    private UUID storeId;

    @Column(name = "supplier_id", nullable = false)
    private UUID supplierId;

    @Column(nullable = false, updatable = false)
    private String number;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private PurchaseStatus status;

    @Column(name = "expected_date")
    private LocalDate expectedDate;

    private String notes;

    @OneToMany(mappedBy = "order", cascade = CascadeType.ALL, orphanRemoval = true)
    @OrderBy("id")
    private List<PurchaseOrderItem> items = new ArrayList<>();

    public PurchaseOrder(UUID tenantId, UUID storeId, UUID supplierId, String number, LocalDate expectedDate,
                         String notes) {
        this.tenantId = tenantId;
        this.storeId = storeId;
        this.supplierId = supplierId;
        this.number = number;
        this.status = PurchaseStatus.DRAFT;
        this.expectedDate = expectedDate;
        this.notes = notes;
    }

    public void addItem(UUID variantId, BigDecimal quantity, BigDecimal unitCost) {
        addItem(variantId, quantity, unitCost, null, null);
    }

    public void addItem(UUID variantId, BigDecimal quantity, BigDecimal unitCost, MeasureUnit purchaseUnit,
                        BigDecimal purchaseFactor) {
        items.add(new PurchaseOrderItem(this, variantId, quantity, unitCost, purchaseUnit, purchaseFactor));
    }

    public void replaceDraft(UUID supplierId, LocalDate expectedDate, String notes) {
        this.supplierId = supplierId;
        this.expectedDate = expectedDate;
        this.notes = notes;
        items.clear();
    }

    public void send() {
        this.status = PurchaseStatus.SENT;
    }

    public void cancel() {
        this.status = PurchaseStatus.CANCELLED;
    }

    public void refreshStatus() {
        boolean any = items.stream().anyMatch(item -> item.getReceivedQuantity().compareTo(BigDecimal.ZERO) > 0);
        boolean all = items.stream().allMatch(item -> item.getReceivedQuantity().compareTo(item.getQuantity()) >= 0);
        if (all && any) {
            this.status = PurchaseStatus.RECEIVED;
        } else if (any) {
            this.status = PurchaseStatus.PARTIALLY_RECEIVED;
        }
    }

    public boolean draft() {
        return status == PurchaseStatus.DRAFT;
    }

    public boolean receivable() {
        return status == PurchaseStatus.DRAFT || status == PurchaseStatus.SENT
                || status == PurchaseStatus.PARTIALLY_RECEIVED;
    }

    public boolean cancellable() {
        return (status == PurchaseStatus.DRAFT || status == PurchaseStatus.SENT)
                && items.stream().allMatch(item -> item.getReceivedQuantity().compareTo(BigDecimal.ZERO) == 0);
    }
}
