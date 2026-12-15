package com.slsmart.inventory.domain;

import com.slsmart.shared.domain.Address;
import com.slsmart.shared.domain.AuditableEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Embedded;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import java.util.UUID;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.TenantId;

@Entity
@Table(name = "supplier")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Supplier extends AuditableEntity {

    @TenantId
    @Column(name = "tenant_id", nullable = false, updatable = false)
    private UUID tenantId;

    @Column(nullable = false)
    private String name;

    @Column(name = "trade_name")
    private String tradeName;

    private String document;

    private String email;

    private String phone;

    private String notes;

    @Embedded
    private Address address;

    @Column(nullable = false)
    private boolean active;

    public Supplier(UUID tenantId, String name, String tradeName, String document, String email, String phone,
                    String notes, Address address) {
        this.tenantId = tenantId;
        this.active = true;
        update(name, tradeName, document, email, phone, notes, address);
    }

    public void update(String name, String tradeName, String document, String email, String phone, String notes,
                       Address address) {
        this.name = name;
        this.tradeName = tradeName;
        this.document = document;
        this.email = email;
        this.phone = phone;
        this.notes = notes;
        this.address = address;
    }

    public void activate() {
        this.active = true;
    }

    public void deactivate() {
        this.active = false;
    }
}
