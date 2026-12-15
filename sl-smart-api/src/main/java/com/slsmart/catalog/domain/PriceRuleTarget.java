package com.slsmart.catalog.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import java.util.UUID;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.TenantId;

/** Alvo de uma promoção: um produto (todas as variações), uma variação ou uma categoria (com subcategorias). */
@Entity
@Table(name = "price_rule_target")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class PriceRuleTarget {

    public enum Kind { PRODUCT, VARIANT, CATEGORY }

    @Id
    private UUID id;

    @TenantId
    @Column(name = "tenant_id", nullable = false, updatable = false)
    private UUID tenantId;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "rule_id", nullable = false, updatable = false)
    private PriceRule rule;

    @Column(name = "product_id", updatable = false)
    private UUID productId;

    @Column(name = "variant_id", updatable = false)
    private UUID variantId;

    @Column(name = "category_id", updatable = false)
    private UUID categoryId;

    PriceRuleTarget(PriceRule rule, Kind kind, UUID targetId) {
        this.id = UUID.randomUUID();
        this.tenantId = rule.getTenantId();
        this.rule = rule;
        switch (kind) {
            case PRODUCT -> this.productId = targetId;
            case VARIANT -> this.variantId = targetId;
            case CATEGORY -> this.categoryId = targetId;
        }
    }

    public Kind kind() {
        if (productId != null) {
            return Kind.PRODUCT;
        }
        return variantId != null ? Kind.VARIANT : Kind.CATEGORY;
    }

    public UUID targetId() {
        if (productId != null) {
            return productId;
        }
        return variantId != null ? variantId : categoryId;
    }
}
