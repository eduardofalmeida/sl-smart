package com.slsmart.inventory.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EntityListeners;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.TenantId;
import org.springframework.data.annotation.CreatedBy;
import org.springframework.data.annotation.CreatedDate;
import org.springframework.data.jpa.domain.support.AuditingEntityListener;

/** Registro imutável de entrada ou saída. Correção = nova movimentação. */
@Entity
@Table(name = "stock_movement")
@EntityListeners(AuditingEntityListener.class)
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class StockMovement {

    @Id
    private UUID id;

    @TenantId
    @Column(name = "tenant_id", nullable = false, updatable = false)
    private UUID tenantId;

    @Column(name = "store_id", nullable = false, updatable = false)
    private UUID storeId;

    @Column(name = "variant_id", nullable = false, updatable = false)
    private UUID variantId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, updatable = false)
    private MovementDirection direction;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, updatable = false)
    private StockReason reason;

    @Column(nullable = false, updatable = false)
    private BigDecimal quantity;

    @Column(name = "unit_cost", updatable = false)
    private BigDecimal unitCost;

    @Column(name = "balance_after", nullable = false, updatable = false)
    private BigDecimal balanceAfter;

    @Column(name = "avg_cost_after", nullable = false, updatable = false)
    private BigDecimal avgCostAfter;

    @Column(name = "lot_id", updatable = false)
    private UUID lotId;

    @Column(name = "lot_code", updatable = false)
    private String lotCode;

    @Column(name = "expiry_date", updatable = false)
    private LocalDate expiryDate;

    @Column(name = "reference_type", updatable = false)
    private String referenceType;

    @Column(name = "reference_id", updatable = false)
    private UUID referenceId;

    @Column(updatable = false)
    private String notes;

    @CreatedDate
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @CreatedBy
    @Column(name = "created_by", updatable = false)
    private UUID createdBy;

    public StockMovement(UUID tenantId, UUID storeId, UUID variantId, StockReason reason, BigDecimal quantity,
                         BigDecimal unitCost, BigDecimal balanceAfter, BigDecimal avgCostAfter, UUID lotId,
                         String lotCode, LocalDate expiryDate, String referenceType, UUID referenceId, String notes) {
        this.id = UUID.randomUUID();
        this.tenantId = tenantId;
        this.storeId = storeId;
        this.variantId = variantId;
        this.direction = reason.direction();
        this.reason = reason;
        this.quantity = quantity;
        this.unitCost = unitCost;
        this.balanceAfter = balanceAfter;
        this.avgCostAfter = avgCostAfter;
        this.lotId = lotId;
        this.lotCode = lotCode;
        this.expiryDate = expiryDate;
        this.referenceType = referenceType;
        this.referenceId = referenceId;
        this.notes = notes;
    }
}
