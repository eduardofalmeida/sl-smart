package com.slsmart.customers.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EntityListeners;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.TenantId;
import org.springframework.data.annotation.CreatedBy;
import org.springframework.data.annotation.CreatedDate;
import org.springframework.data.jpa.domain.support.AuditingEntityListener;

@Entity
@Table(name = "loyalty_transaction")
@EntityListeners(AuditingEntityListener.class)
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class LoyaltyTransaction {

    @Id
    private UUID id;

    @TenantId
    @Column(name = "tenant_id", nullable = false, updatable = false)
    private UUID tenantId;

    @Column(name = "account_id", nullable = false, updatable = false)
    private UUID accountId;

    @Column(name = "customer_id", nullable = false, updatable = false)
    private UUID customerId;

    @Column(name = "sale_id", updatable = false)
    private UUID saleId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, updatable = false)
    private LoyaltyKind kind;

    @Column(nullable = false, updatable = false)
    private int points;

    @Column(updatable = false)
    private String notes;

    @CreatedDate
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @CreatedBy
    @Column(name = "created_by", updatable = false)
    private UUID createdBy;

    public LoyaltyTransaction(UUID tenantId, UUID accountId, UUID customerId, UUID saleId, LoyaltyKind kind,
                              int points, String notes) {
        this.id = UUID.randomUUID();
        this.tenantId = tenantId;
        this.accountId = accountId;
        this.customerId = customerId;
        this.saleId = saleId;
        this.kind = kind;
        this.points = points;
        this.notes = notes;
    }
}
