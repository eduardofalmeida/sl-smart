package com.slsmart.catalog.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.IdClass;
import jakarta.persistence.Table;
import java.io.Serializable;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;
import lombok.AccessLevel;
import lombok.AllArgsConstructor;
import lombok.EqualsAndHashCode;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.TenantId;

/** Preço de venda de uma variação em uma loja (substitui o preço base do catálogo). */
@Entity
@Table(name = "product_store_price")
@IdClass(StorePrice.Key.class)
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class StorePrice {

    @Id
    @Column(name = "store_id")
    private UUID storeId;

    @Id
    @Column(name = "variant_id")
    private UUID variantId;

    @TenantId
    @Column(name = "tenant_id", nullable = false, updatable = false)
    private UUID tenantId;

    @Column(name = "sale_price", nullable = false)
    private BigDecimal salePrice;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    @Column(name = "updated_by")
    private UUID updatedBy;

    @Getter
    @NoArgsConstructor
    @EqualsAndHashCode
    @AllArgsConstructor
    public static class Key implements Serializable {
        private UUID storeId;
        private UUID variantId;
    }

    public StorePrice(UUID tenantId, UUID storeId, UUID variantId) {
        this.tenantId = tenantId;
        this.storeId = storeId;
        this.variantId = variantId;
    }

    public void change(BigDecimal salePrice, Instant at, UUID by) {
        this.salePrice = salePrice;
        this.updatedAt = at;
        this.updatedBy = by;
    }
}
