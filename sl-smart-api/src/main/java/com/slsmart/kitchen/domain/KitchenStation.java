package com.slsmart.kitchen.domain;

import com.slsmart.shared.domain.AuditableEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import java.util.UUID;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.TenantId;

@Entity
@Table(name = "kitchen_station")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class KitchenStation extends AuditableEntity {

    @TenantId
    @Column(name = "tenant_id", nullable = false, updatable = false)
    private UUID tenantId;

    @Column(name = "store_id", nullable = false, updatable = false)
    private UUID storeId;

    @Column(nullable = false)
    private String name;

    @Column(nullable = false)
    private String code;

    @Column(name = "alert_after_minutes", nullable = false)
    private int alertAfterMinutes;

    @Column(name = "sort_order", nullable = false)
    private int sortOrder;

    @Column(nullable = false)
    private boolean active;

    public KitchenStation(UUID tenantId, UUID storeId, String name, String code, int alertAfterMinutes, int sortOrder) {
        this.tenantId = tenantId;
        this.storeId = storeId;
        this.name = name;
        this.code = code;
        this.alertAfterMinutes = alertAfterMinutes;
        this.sortOrder = sortOrder;
        this.active = true;
    }

    public void update(String name, int alertAfterMinutes, int sortOrder) {
        this.name = name;
        this.alertAfterMinutes = alertAfterMinutes;
        this.sortOrder = sortOrder;
    }

    public void activate() {
        this.active = true;
    }

    public void deactivate() {
        this.active = false;
    }
}
