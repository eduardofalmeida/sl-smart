package com.slsmart.sales.domain;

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
@Table(name = "payment_transaction")
@EntityListeners(AuditingEntityListener.class)
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class PaymentTransaction {

    @Id
    private UUID id;

    @TenantId
    @Column(name = "tenant_id", nullable = false, updatable = false)
    private UUID tenantId;

    @Column(name = "payment_id", nullable = false, updatable = false)
    private UUID paymentId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, updatable = false)
    private PaymentTransactionType type;

    @Column(updatable = false)
    private String notes;

    @Enumerated(EnumType.STRING)
    @Column(name = "confirmed_by", updatable = false)
    private PaymentConfirmedBy confirmedBy;

    @CreatedDate
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @CreatedBy
    @Column(name = "created_by", updatable = false)
    private UUID createdBy;

    public PaymentTransaction(UUID tenantId, UUID paymentId, PaymentTransactionType type, String notes) {
        this(tenantId, paymentId, type, notes, null);
    }

    public PaymentTransaction(UUID tenantId, UUID paymentId, PaymentTransactionType type, String notes,
                              PaymentConfirmedBy confirmedBy) {
        this.id = UUID.randomUUID();
        this.tenantId = tenantId;
        this.paymentId = paymentId;
        this.type = type;
        this.notes = notes;
        this.confirmedBy = confirmedBy;
    }
}
