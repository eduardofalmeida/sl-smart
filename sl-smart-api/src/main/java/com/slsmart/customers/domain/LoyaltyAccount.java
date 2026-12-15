package com.slsmart.customers.domain;

import com.slsmart.shared.domain.AuditableEntity;
import com.slsmart.shared.exception.BusinessRuleException;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import java.util.UUID;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.TenantId;

@Entity
@Table(name = "loyalty_account")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class LoyaltyAccount extends AuditableEntity {

    @TenantId
    @Column(name = "tenant_id", nullable = false, updatable = false)
    private UUID tenantId;

    @Column(name = "customer_id", nullable = false, updatable = false)
    private UUID customerId;

    @Column(nullable = false)
    private int points;

    public LoyaltyAccount(UUID tenantId, UUID customerId) {
        this.tenantId = tenantId;
        this.customerId = customerId;
        this.points = 0;
    }

    public void apply(int delta) {
        int next = this.points + delta;
        if (next < 0) {
            throw new BusinessRuleException("Saldo de pontos insuficiente.");
        }
        this.points = next;
    }
}
