package com.slsmart.sales.domain;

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

@Entity
@Table(name = "pos_favorite")
@IdClass(PosFavorite.Key.class)
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class PosFavorite {

    @Id
    @Column(name = "user_id")
    private UUID userId;

    @Id
    @Column(name = "variant_id")
    private UUID variantId;

    @TenantId
    @Column(name = "tenant_id", nullable = false, updatable = false)
    private UUID tenantId;

    @Column(name = "sort_order", nullable = false)
    private int sortOrder;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    public PosFavorite(UUID tenantId, UUID userId, UUID variantId, int sortOrder, Instant createdAt) {
        this.tenantId = tenantId;
        this.userId = userId;
        this.variantId = variantId;
        this.sortOrder = sortOrder;
        this.createdAt = createdAt;
    }

    @Getter
    @NoArgsConstructor
    @AllArgsConstructor
    @EqualsAndHashCode
    public static class Key implements Serializable {
        private UUID userId;
        private UUID variantId;
    }
}
