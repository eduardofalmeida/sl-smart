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

/** Opção de um grupo de adicionais, com preço acrescido ao item. */
@Entity
@Table(name = "product_addon")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Addon {

    @Id
    private UUID id;

    @TenantId
    @Column(name = "tenant_id", nullable = false, updatable = false)
    private UUID tenantId;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "group_id", nullable = false, updatable = false)
    private AddonGroup group;

    @Column(nullable = false)
    private String name;

    @Column(nullable = false)
    private BigDecimal price;

    @Column(nullable = false)
    private boolean active;

    @Column(name = "sort_order", nullable = false)
    private int sortOrder;

    /** Insumo baixado do estoque a cada adicional vendido (D-126); nulo quando não baixa nada. */
    @Column(name = "ingredient_variant_id")
    private UUID ingredientVariantId;

    @Column(name = "ingredient_quantity")
    private BigDecimal ingredientQuantity;

    Addon(AddonGroup group, String name, BigDecimal price, boolean active, int sortOrder) {
        this.id = UUID.randomUUID();
        this.tenantId = group.getTenantId();
        this.group = group;
        update(name, price, active, sortOrder);
    }

    public void useIngredient(UUID variantId, BigDecimal quantity) {
        boolean set = variantId != null && quantity != null && quantity.signum() > 0;
        this.ingredientVariantId = set ? variantId : null;
        this.ingredientQuantity = set ? quantity : null;
    }

    public void update(String name, BigDecimal price, boolean active, int sortOrder) {
        this.name = name;
        this.price = price;
        this.active = active;
        this.sortOrder = sortOrder;
    }
}
