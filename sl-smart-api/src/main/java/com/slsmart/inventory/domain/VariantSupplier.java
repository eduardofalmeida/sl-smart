package com.slsmart.inventory.domain;

import com.slsmart.catalog.domain.MeasureUnit;
import com.slsmart.shared.domain.BaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.util.UUID;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.TenantId;

/**
 * Fornecedor que vende a variação (D-127): código do item no fornecedor, embalagem, prazo de entrega e o
 * custo da unidade de estoque no último recebimento. No máximo um preferido por variação.
 */
@Entity
@Table(name = "variant_supplier")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class VariantSupplier extends BaseEntity {

    @TenantId
    @Column(name = "tenant_id", nullable = false, updatable = false)
    private UUID tenantId;

    @Column(name = "variant_id", nullable = false, updatable = false)
    private UUID variantId;

    @Column(name = "supplier_id", nullable = false, updatable = false)
    private UUID supplierId;

    @Column(nullable = false)
    private boolean preferred;

    @Column(name = "supplier_code")
    private String supplierCode;

    @Column(name = "last_cost")
    private BigDecimal lastCost;

    @Column(name = "last_received_at")
    private Instant lastReceivedAt;

    @Enumerated(EnumType.STRING)
    @Column(name = "purchase_unit", length = 3)
    private MeasureUnit purchaseUnit;

    @Column(name = "purchase_factor")
    private BigDecimal purchaseFactor;

    @Column(name = "lead_time_days")
    private Integer leadTimeDays;

    public VariantSupplier(UUID tenantId, UUID variantId, UUID supplierId) {
        this.tenantId = tenantId;
        this.variantId = variantId;
        this.supplierId = supplierId;
    }

    public void update(String supplierCode, MeasureUnit purchaseUnit, BigDecimal purchaseFactor, Integer leadTimeDays) {
        this.supplierCode = supplierCode;
        boolean packaged = purchaseUnit != null && purchaseFactor != null && purchaseFactor.signum() > 0;
        this.purchaseUnit = packaged ? purchaseUnit : null;
        this.purchaseFactor = packaged ? purchaseFactor : null;
        this.leadTimeDays = leadTimeDays;
    }

    public void markPreferred(boolean preferred) {
        this.preferred = preferred;
    }

    /** Recebimento de um pedido deste fornecedor: guarda o custo da unidade de estoque. */
    public void recordReceipt(BigDecimal stockUnitCost, Instant at) {
        this.lastCost = stockUnitCost.setScale(2, RoundingMode.HALF_UP);
        this.lastReceivedAt = at;
    }

    public boolean packaged() {
        return purchaseUnit != null && purchaseFactor != null;
    }
}
