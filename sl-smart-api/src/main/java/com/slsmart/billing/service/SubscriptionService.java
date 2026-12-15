package com.slsmart.billing.service;

import com.slsmart.billing.domain.BillingCycle;
import com.slsmart.billing.domain.PaymentStatus;
import com.slsmart.billing.domain.Plan;
import com.slsmart.billing.domain.Subscription;
import com.slsmart.billing.domain.SubscriptionPayment;
import com.slsmart.billing.domain.SubscriptionStatus;
import com.slsmart.billing.dto.ChangePlanRequest;
import com.slsmart.billing.dto.PlatformMetricsResponse;
import com.slsmart.billing.dto.RecordPaymentRequest;
import com.slsmart.billing.dto.SubscriptionPaymentResponse;
import com.slsmart.billing.dto.SubscriptionResponse;
import com.slsmart.billing.gateway.BillingGateway;
import com.slsmart.billing.gateway.ChargeRequest;
import com.slsmart.billing.gateway.ChargeResult;
import com.slsmart.billing.repository.PlanRepository;
import com.slsmart.billing.repository.SubscriptionPaymentRepository;
import com.slsmart.billing.repository.SubscriptionRepository;
import com.slsmart.shared.audit.AuditActions;
import com.slsmart.shared.audit.AuditEvent;
import com.slsmart.shared.exception.BusinessRuleException;
import com.slsmart.shared.exception.ResourceNotFoundException;
import com.slsmart.shared.tenant.TenantContext;
import com.slsmart.tenant.domain.Tenant;
import com.slsmart.tenant.repository.TenantRepository;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

@Service
public class SubscriptionService {

    public static final String BASIC_CODE = "BASIC";

    private final SubscriptionRepository subscriptions;
    private final SubscriptionPaymentRepository payments;
    private final PlanRepository plans;
    private final TenantRepository tenants;
    private final BillingGateway gateway;
    private final ApplicationEventPublisher events;
    private final TransactionTemplate tx;
    private final Clock clock;

    public SubscriptionService(SubscriptionRepository subscriptions, SubscriptionPaymentRepository payments,
                               PlanRepository plans, TenantRepository tenants, BillingGateway gateway,
                               ApplicationEventPublisher events, TransactionTemplate tx, Clock clock) {
        this.subscriptions = subscriptions;
        this.payments = payments;
        this.plans = plans;
        this.tenants = tenants;
        this.gateway = gateway;
        this.events = events;
        this.tx = tx;
        this.clock = clock;
    }

    @Transactional
    public Subscription startTrial(UUID tenantId) {
        if (subscriptions.findByTenantId(tenantId).isPresent()) {
            return subscriptions.findByTenantId(tenantId).orElseThrow();
        }
        Plan basic = plans.findByCode(BASIC_CODE).orElseThrow(() -> new ResourceNotFoundException("Plano"));
        Subscription saved = subscriptions.saveAndFlush(new Subscription(tenantId, basic, clock.instant()));
        events.publishEvent(AuditEvent.of(AuditActions.SUBSCRIPTION_STARTED).entity("SUBSCRIPTION", saved.getId())
                .tenant(tenantId).change(null, toResponse(saved)).build());
        return saved;
    }

    public List<SubscriptionResponse> list() {
        return TenantContext.callAsSystem(() -> tx.execute(status -> subscriptions.findAllWithPlan().stream()
                .map(this::toResponse).toList()));
    }

    public SubscriptionResponse get(UUID id) {
        return TenantContext.callAsSystem(() -> tx.execute(status -> toResponse(load(id))));
    }

    public SubscriptionResponse changePlan(UUID id, ChangePlanRequest request) {
        return TenantContext.callAsSystem(() -> tx.execute(status -> {
            Subscription subscription = load(id);
            Plan plan = plans.findById(request.planId()).orElseThrow(() -> new ResourceNotFoundException("Plano"));
            if (!plan.isActive()) {
                throw new BusinessRuleException("O plano informado está inativo.");
            }
            SubscriptionResponse before = toResponse(subscription);
            subscription.changePlan(plan, request.billingCycle(), clock.instant());
            SubscriptionResponse after = toResponse(subscriptions.saveAndFlush(subscription));
            events.publishEvent(AuditEvent.of(AuditActions.SUBSCRIPTION_CHANGED)
                    .entity("SUBSCRIPTION", id).tenant(subscription.getTenantId())
                    .change(before, after).build());
            return after;
        }));
    }

    public SubscriptionPaymentResponse recordPayment(UUID subscriptionId, RecordPaymentRequest request) {
        return TenantContext.callAsSystem(() -> tx.execute(status -> {
            Subscription subscription = load(subscriptionId);
            Instant now = clock.instant();
            ChargeResult charge = gateway.charge(new ChargeRequest(subscription.getTenantId(), subscription.getId(),
                    request.amount(), request.reference()));
            SubscriptionPayment payment = new SubscriptionPayment(subscription.getTenantId(), subscription,
                    request.amount(), now, charge.reference());
            if (request.paid() || charge.paid()) {
                payment.markPaid(now, charge.reference());
                subscription.activate(now);
                activateTenant(subscription.getTenantId());
            }
            SubscriptionPayment saved = payments.saveAndFlush(payment);
            subscriptions.saveAndFlush(subscription);
            events.publishEvent(AuditEvent.of(AuditActions.SUBSCRIPTION_PAYMENT)
                    .entity("SUBSCRIPTION_PAYMENT", saved.getId()).tenant(subscription.getTenantId())
                    .change(null, toPayment(saved)).build());
            return toPayment(saved);
        }));
    }

    public SubscriptionResponse markDelinquent(UUID id) {
        return TenantContext.callAsSystem(() -> tx.execute(status -> {
            Subscription subscription = load(id);
            subscription.markPastDue();
            suspendTenant(subscription.getTenantId());
            SubscriptionResponse after = toResponse(subscriptions.saveAndFlush(subscription));
            events.publishEvent(AuditEvent.of(AuditActions.TENANT_SUSPENDED)
                    .entity("TENANT", subscription.getTenantId()).tenant(subscription.getTenantId())
                    .reason("Inadimplência").build());
            return after;
        }));
    }

    public SubscriptionResponse reactivate(UUID id) {
        return TenantContext.callAsSystem(() -> tx.execute(status -> {
            Subscription subscription = load(id);
            subscription.activate(clock.instant());
            activateTenant(subscription.getTenantId());
            SubscriptionResponse after = toResponse(subscriptions.saveAndFlush(subscription));
            events.publishEvent(AuditEvent.of(AuditActions.TENANT_REACTIVATED)
                    .entity("TENANT", subscription.getTenantId()).tenant(subscription.getTenantId()).build());
            return after;
        }));
    }

    public int processOverdue() {
        return TenantContext.callAsSystem(() -> tx.execute(status -> {
            Instant now = clock.instant();
            int count = 0;
            for (SubscriptionPayment payment : payments.findByStatusAndDueAtBefore(PaymentStatus.PENDING, now)) {
                payment.markFailed();
                payments.save(payment);
                Subscription subscription = payment.getSubscription();
                subscription.markPastDue();
                subscriptions.save(subscription);
                suspendTenant(subscription.getTenantId());
                count++;
            }
            return count;
        }));
    }

    public PlatformMetricsResponse metrics() {
        return TenantContext.callAsSystem(() -> tx.execute(status -> {
            List<Subscription> rows = subscriptions.findAllWithPlan();
            BigDecimal mrr = rows.stream()
                    .filter(row -> row.getStatus() == SubscriptionStatus.ACTIVE
                            || row.getStatus() == SubscriptionStatus.TRIAL)
                    .map(this::monthlyValue)
                    .reduce(BigDecimal.ZERO, BigDecimal::add)
                    .setScale(2, RoundingMode.HALF_UP);
            return new PlatformMetricsResponse(mrr,
                    rows.stream().filter(row -> row.getStatus() == SubscriptionStatus.ACTIVE).count(),
                    rows.stream().filter(row -> row.getStatus() == SubscriptionStatus.TRIAL).count(),
                    rows.stream().filter(row -> row.getStatus() == SubscriptionStatus.PAST_DUE).count(),
                    tenants.count());
        }));
    }

    public List<SubscriptionPaymentResponse> payments(UUID subscriptionId) {
        return TenantContext.callAsSystem(() -> tx.execute(status -> {
            load(subscriptionId);
            return payments.findBySubscriptionIdOrderByDueAtDesc(subscriptionId).stream()
                    .map(SubscriptionService::toPayment).toList();
        }));
    }

    /** Confirma cobrança pendente pela referência do gateway, já no tenant informado. */
    public SubscriptionPaymentResponse confirmByReference(UUID tenantId, String reference) {
        return TenantContext.callInTenant(tenantId, () -> tx.execute(status -> {
            SubscriptionPayment payment = payments.findByTenantIdAndReference(tenantId, reference)
                    .orElseThrow(() -> new ResourceNotFoundException("Cobrança"));
            if (payment.getStatus() == PaymentStatus.PAID) {
                return toPayment(payment);
            }
            Instant now = clock.instant();
            payment.markPaid(now, reference);
            Subscription subscription = payment.getSubscription();
            subscription.activate(now);
            activateTenant(subscription.getTenantId());
            payments.saveAndFlush(payment);
            subscriptions.saveAndFlush(subscription);
            events.publishEvent(AuditEvent.of(AuditActions.SUBSCRIPTION_PAYMENT)
                    .entity("SUBSCRIPTION_PAYMENT", payment.getId()).tenant(subscription.getTenantId())
                    .change(null, toPayment(payment)).build());
            return toPayment(payment);
        }));
    }

    private Subscription load(UUID id) {
        return subscriptions.findById(id).orElseThrow(() -> new ResourceNotFoundException("Assinatura"));
    }

    private void suspendTenant(UUID tenantId) {
        Tenant tenant = tenants.findById(tenantId).orElseThrow(() -> new ResourceNotFoundException("Empresa"));
        tenant.suspend();
        tenants.save(tenant);
    }

    private void activateTenant(UUID tenantId) {
        Tenant tenant = tenants.findById(tenantId).orElseThrow(() -> new ResourceNotFoundException("Empresa"));
        tenant.activate();
        tenants.save(tenant);
    }

    private BigDecimal monthlyValue(Subscription subscription) {
        BigDecimal price = subscription.getPlan().priceOf(subscription.getBillingCycle());
        return subscription.getBillingCycle() == BillingCycle.YEARLY
                ? price.divide(BigDecimal.valueOf(12), 2, RoundingMode.HALF_UP) : price;
    }

    private SubscriptionResponse toResponse(Subscription subscription) {
        String tenantName = tenants.findById(subscription.getTenantId()).map(Tenant::getTradeName).orElse("");
        return new SubscriptionResponse(subscription.getId(), subscription.getTenantId(), tenantName,
                PlanResponses.of(subscription.getPlan()), subscription.getStatus(), subscription.getBillingCycle(),
                subscription.getTrialEndsAt(), subscription.getCurrentPeriodStart(),
                subscription.getCurrentPeriodEnd(), subscription.getCreatedAt(),
                subscription.getVersion() == null ? 0 : subscription.getVersion());
    }

    private static SubscriptionPaymentResponse toPayment(SubscriptionPayment payment) {
        return new SubscriptionPaymentResponse(payment.getId(), payment.getSubscription().getId(), payment.getAmount(),
                payment.getStatus(), payment.getDueAt(), payment.getPaidAt(), payment.getReference());
    }
}
