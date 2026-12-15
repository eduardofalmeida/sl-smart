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

/** Ingrediente da ficha técnica, consumido por unidade vendida da variação. */
@Entity
@Table(name = "recipe_item")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class RecipeItem {

    @Id
    private UUID id;

    @TenantId
    @Column(name = "tenant_id", nullable = false, updatable = false)
    private UUID tenantId;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "variant_id", nullable = false, updatable = false)
    private ProductVariant variant;

    @Column(name = "ingredient_variant_id", nullable = false, updatable = false)
    private UUID ingredientVariantId;

    @Column(nullable = false)
    private BigDecimal quantity;

    @Column(name = "sort_order", nullable = false)
    private int sortOrder;

    RecipeItem(ProductVariant variant, UUID ingredientVariantId, BigDecimal quantity, int sortOrder) {
        this.id = UUID.randomUUID();
        this.tenantId = variant.getTenantId();
        this.variant = variant;
        this.ingredientVariantId = ingredientVariantId;
        update(quantity, sortOrder);
    }

    void update(BigDecimal quantity, int sortOrder) {
        this.quantity = quantity;
        this.sortOrder = sortOrder;
    }
}
