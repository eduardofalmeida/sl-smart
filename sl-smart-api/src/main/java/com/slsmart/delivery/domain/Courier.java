package com.slsmart.delivery.domain;

import com.slsmart.shared.domain.AuditableEntity;
import com.slsmart.shared.validation.Normalizers;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import java.util.UUID;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.TenantId;

@Entity
@Table(name = "courier")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Courier extends AuditableEntity {

    @TenantId
    @Column(name = "tenant_id", nullable = false, updatable = false)
    private UUID tenantId;

    @Column(name = "store_id", nullable = false, updatable = false)
    private UUID storeId;

    @Column(nullable = false)
    private String name;

    private String phone;

    @Column(nullable = false)
    private boolean active;

    public Courier(UUID tenantId, UUID storeId, String name, String phone, boolean active) {
        this.tenantId = tenantId;
        this.storeId = storeId;
        this.name = Normalizers.text(name);
        this.phone = Normalizers.phone(phone);
        this.active = active;
    }

    public void update(String name, String phone, boolean active) {
        this.name = Normalizers.text(name);
        this.phone = Normalizers.phone(phone);
        this.active = active;
        touch();
    }
}
