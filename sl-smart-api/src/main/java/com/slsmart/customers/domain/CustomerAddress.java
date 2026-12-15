package com.slsmart.customers.domain;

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
@Table(name = "customer_address")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class CustomerAddress extends AuditableEntity {

    @TenantId
    @Column(name = "tenant_id", nullable = false, updatable = false)
    private UUID tenantId;

    @Column(name = "customer_id", nullable = false, updatable = false)
    private UUID customerId;

    @Column(nullable = false)
    private String label;

    @Column(name = "is_default", nullable = false)
    private boolean defaultAddress;

    @Embedded
    private Address address;

    public CustomerAddress(UUID tenantId, UUID customerId, String label, boolean defaultAddress, Address address) {
        this.tenantId = tenantId;
        this.customerId = customerId;
        update(label, defaultAddress, address);
    }

    public void update(String label, boolean defaultAddress, Address address) {
        this.label = label;
        this.defaultAddress = defaultAddress;
        this.address = address;
    }

    public void anonymize() {
        this.label = "removido";
        this.defaultAddress = false;
        this.address = new Address("—", "—", null, "—", "—", "—", "00000000");
    }

    public void clearDefault() {
        this.defaultAddress = false;
    }
}
