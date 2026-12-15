package com.slsmart.catalog.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.IdClass;
import jakarta.persistence.Table;
import java.io.Serializable;
import java.time.Instant;
import java.util.UUID;
import lombok.AccessLevel;
import lombok.AllArgsConstructor;
import lombok.EqualsAndHashCode;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.TenantId;

/** Disponibilidade de um produto em uma loja. Sem registro, o produto está disponível. */
@Entity
@Table(name = "product_store_availability")
@IdClass(StoreAvailability.Key.class)
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class StoreAvailability {

    @Id
    @Column(name = "store_id")
    private UUID storeId;

    @Id
    @Column(name = "product_id")
    private UUID productId;

    @TenantId
    @Column(name = "tenant_id", nullable = false, updatable = false)
    private UUID tenantId;

    @Column(nullable = false)
    private boolean available;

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
        private UUID productId;
    }

    public StoreAvailability(UUID tenantId, UUID storeId, UUID productId) {
        this.tenantId = tenantId;
        this.storeId = storeId;
        this.productId = productId;
    }

    public void change(boolean available, Instant at, UUID by) {
        this.available = available;
        this.updatedAt = at;
        this.updatedBy = by;
    }
}
