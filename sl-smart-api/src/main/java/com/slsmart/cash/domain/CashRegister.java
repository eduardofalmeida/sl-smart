package com.slsmart.cash.domain;

import com.slsmart.shared.domain.AuditableEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import java.util.UUID;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.TenantId;

/** Terminal de caixa da loja. */
@Entity
@Table(name = "cash_register")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class CashRegister extends AuditableEntity {

    @TenantId
    @Column(name = "tenant_id", nullable = false, updatable = false)
    private UUID tenantId;

    @Column(name = "store_id", nullable = false, updatable = false)
    private UUID storeId;

    @Column(nullable = false)
    private String name;

    @Column(nullable = false)
    private boolean active;

    public CashRegister(UUID tenantId, UUID storeId, String name) {
        this.tenantId = tenantId;
        this.storeId = storeId;
        this.name = name;
        this.active = true;
    }

    public void rename(String name) {
        this.name = name;
    }

    public void activate() {
        this.active = true;
    }

    public void deactivate() {
        this.active = false;
    }
}
