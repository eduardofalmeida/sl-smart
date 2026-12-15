package com.slsmart.billing.domain;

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
import java.time.Instant;
import java.time.Period;
import java.util.UUID;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.TenantId;

@Entity
@Table(name = "subscription")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Subscription extends AuditableEntity {

    static final int TRIAL_DAYS = 14;

    @TenantId
    @Column(name = "tenant_id", nullable = false, updatable = false)
    private UUID tenantId;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "plan_id", nullable = false)
    private Plan plan;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private SubscriptionStatus status;

    @Enumerated(EnumType.STRING)
    @Column(name = "billing_cycle", nullable = false)
    private BillingCycle billingCycle;

    @Column(name = "trial_ends_at")
    private Instant trialEndsAt;

    @Column(name = "current_period_start", nullable = false)
    private Instant currentPeriodStart;

    @Column(name = "current_period_end", nullable = false)
    private Instant currentPeriodEnd;

    public Subscription(UUID tenantId, Plan plan, Instant now) {
        this.tenantId = tenantId;
        this.plan = plan;
        this.status = SubscriptionStatus.TRIAL;
        this.billingCycle = BillingCycle.MONTHLY;
        this.currentPeriodStart = now;
        this.trialEndsAt = now.plus(Period.ofDays(TRIAL_DAYS));
        this.currentPeriodEnd = this.trialEndsAt;
    }

    public void changePlan(Plan plan, BillingCycle cycle, Instant now) {
        if (status == SubscriptionStatus.CANCELLED) {
            throw new BusinessRuleException("Não é possível alterar uma assinatura cancelada.");
        }
        this.plan = plan;
        this.billingCycle = cycle;
        this.currentPeriodStart = now;
        this.currentPeriodEnd = cycle == BillingCycle.YEARLY ? now.plus(Period.ofDays(365)) : now.plus(Period.ofDays(30));
        if (status == SubscriptionStatus.TRIAL && trialEndsAt != null && now.isBefore(trialEndsAt)) {
            return;
        }
        this.status = SubscriptionStatus.ACTIVE;
    }

    public void markPastDue() {
        if (status == SubscriptionStatus.CANCELLED) {
            throw new BusinessRuleException("Assinatura cancelada não entra em atraso.");
        }
        this.status = SubscriptionStatus.PAST_DUE;
    }

    public void activate(Instant now) {
        this.status = SubscriptionStatus.ACTIVE;
        this.currentPeriodStart = now;
        this.currentPeriodEnd = billingCycle == BillingCycle.YEARLY
                ? now.plus(Period.ofDays(365)) : now.plus(Period.ofDays(30));
    }

    public void cancel() {
        this.status = SubscriptionStatus.CANCELLED;
    }

    public boolean usable() {
        return status == SubscriptionStatus.TRIAL || status == SubscriptionStatus.ACTIVE;
    }
}
