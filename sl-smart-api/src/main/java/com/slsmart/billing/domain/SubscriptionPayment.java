package com.slsmart.billing.domain;

import com.slsmart.cash.domain.CashSession;
import com.slsmart.shared.domain.AuditableEntity;
import com.slsmart.shared.exception.BusinessRuleException;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.TenantId;

@Entity
@Table(name = "subscription_payment")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class SubscriptionPayment extends AuditableEntity {

    @TenantId
    @Column(name = "tenant_id", nullable = false, updatable = false)
    private UUID tenantId;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "subscription_id", nullable = false, updatable = false)
    private Subscription subscription;

    @Column(nullable = false)
    private BigDecimal amount;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private PaymentStatus status;

    @Column(name = "due_at", nullable = false)
    private Instant dueAt;

    @Column(name = "paid_at")
    private Instant paidAt;

    private String reference;

    public SubscriptionPayment(UUID tenantId, Subscription subscription, BigDecimal amount, Instant dueAt,
                               String reference) {
        this.tenantId = tenantId;
        this.subscription = subscription;
        this.amount = CashSession.money(amount);
        this.status = PaymentStatus.PENDING;
        this.dueAt = dueAt;
        this.reference = reference;
    }

    public void markPaid(Instant at, String reference) {
        if (status == PaymentStatus.PAID) {
            throw new BusinessRuleException("A cobrança já está paga.");
        }
        this.status = PaymentStatus.PAID;
        this.paidAt = at;
        if (reference != null) {
            this.reference = reference;
        }
    }

    public void markFailed() {
        if (status == PaymentStatus.PAID) {
            throw new BusinessRuleException("Não é possível falhar uma cobrança paga.");
        }
        this.status = PaymentStatus.FAILED;
    }
}
