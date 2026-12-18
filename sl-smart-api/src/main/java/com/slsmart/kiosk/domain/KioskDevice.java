package com.slsmart.kiosk.domain;

import com.slsmart.shared.domain.BaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.TenantId;

/** Totem com link próprio (D-129). Só o hash do token é guardado; revogado não volta. */
@Entity
@Table(name = "kiosk_device")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class KioskDevice extends BaseEntity {

    @TenantId
    @Column(name = "tenant_id", nullable = false, updatable = false)
    private UUID tenantId;

    @Column(name = "store_id", nullable = false, updatable = false)
    private UUID storeId;

    @Column(nullable = false, length = 80)
    private String name;

    @Column(name = "token_hash", nullable = false, updatable = false, length = 64)
    private String tokenHash;

    @Column(name = "created_by", nullable = false, updatable = false)
    private UUID createdBy;

    @Column(name = "last_used_at")
    private Instant lastUsedAt;

    @Column(name = "revoked_at")
    private Instant revokedAt;

    @Column(name = "revoked_by")
    private UUID revokedBy;

    public KioskDevice(UUID tenantId, UUID storeId, String name, String tokenHash, UUID createdBy) {
        this.tenantId = tenantId;
        this.storeId = storeId;
        this.name = name;
        this.tokenHash = tokenHash;
        this.createdBy = createdBy;
    }

    public boolean isActive() {
        return revokedAt == null;
    }

    public void revoke(UUID by, Instant at) {
        if (revokedAt == null) {
            this.revokedAt = at;
            this.revokedBy = by;
        }
    }

    public void markUsed(Instant at) {
        this.lastUsedAt = at;
    }
}
