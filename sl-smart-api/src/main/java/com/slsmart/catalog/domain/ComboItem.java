package com.slsmart.catalog.domain;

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

/** Componente de um combo ou kit. */
@Entity
@Table(name = "product_combo_item")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class ComboItem {

    @Id
    private UUID id;

    @TenantId
    @Column(name = "tenant_id", nullable = false, updatable = false)
    private UUID tenantId;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "combo_product_id", nullable = false, updatable = false)
    private Product comboProduct;

    @Column(name = "variant_id", nullable = false, updatable = false)
    private UUID variantId;

    @Column(nullable = false)
    private BigDecimal quantity;

    @Column(name = "sort_order", nullable = false)
    private int sortOrder;

    ComboItem(Product comboProduct, UUID variantId, BigDecimal quantity, int sortOrder) {
        this.id = UUID.randomUUID();
        this.tenantId = comboProduct.getTenantId();
        this.comboProduct = comboProduct;
        this.variantId = variantId;
        update(quantity, sortOrder);
    }

    void update(BigDecimal quantity, int sortOrder) {
        this.quantity = quantity;
        this.sortOrder = sortOrder;
    }
}
