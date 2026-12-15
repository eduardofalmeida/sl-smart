package com.slsmart.billing.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.slsmart.billing.domain.BillingCycle;
import com.slsmart.billing.domain.PaymentStatus;
import com.slsmart.billing.domain.Plan;
import com.slsmart.billing.domain.Subscription;
import com.slsmart.billing.domain.SubscriptionPayment;
import com.slsmart.billing.domain.SubscriptionStatus;
import com.slsmart.billing.dto.ChangePlanRequest;
import com.slsmart.billing.dto.RecordPaymentRequest;
import com.slsmart.billing.gateway.BillingGateway;
import com.slsmart.billing.gateway.ChargeRequest;
import com.slsmart.billing.gateway.ChargeResult;
import com.slsmart.billing.repository.PlanRepository;
import com.slsmart.billing.repository.SubscriptionPaymentRepository;
import com.slsmart.billing.repository.SubscriptionRepository;
import com.slsmart.shared.exception.BusinessRuleException;
import com.slsmart.tenant.domain.Tenant;
import com.slsmart.tenant.repository.TenantRepository;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.transaction.support.TransactionCallback;
import org.springframework.transaction.support.TransactionTemplate;

@ExtendWith(MockitoExtension.class)
class SubscriptionServiceTest {

    @Mock private SubscriptionRepository subscriptions;
    @Mock private SubscriptionPaymentRepository payments;
    @Mock private PlanRepository plans;
    @Mock private TenantRepository tenants;
    @Mock private BillingGateway gateway;
    @Mock private ApplicationEventPublisher events;
    @Mock private TransactionTemplate tx;

    private SubscriptionService service;
    private final Instant now = Instant.parse("2026-10-30T15:00:00Z");
    private final UUID tenantId = UUID.randomUUID();

    @BeforeEach
    void setUp() {
        when(tx.execute(any())).thenAnswer(inv -> inv.<TransactionCallback<?>>getArgument(0).doInTransaction(null));
        service = new SubscriptionService(subscriptions, payments, plans, tenants, gateway, events, tx,
                Clock.fixed(now, ZoneOffset.UTC));
    }

    @Test
    void trialChangePlanPaymentDelinquencyAndMrr() {
        Plan basic = new Plan("BASIC", "Basic", null, new BigDecimal("99.00"), new BigDecimal("990.00"),
                1, 5, false, false, false, false);
        Plan pro = new Plan("PRO", "Pro", null, new BigDecimal("249.00"), new BigDecimal("2490.00"),
                3, 15, true, true, true, true);
        when(subscriptions.findByTenantId(tenantId)).thenReturn(Optional.empty());
        when(plans.findByCode("BASIC")).thenReturn(Optional.of(basic));
        when(subscriptions.saveAndFlush(any(Subscription.class))).thenAnswer(inv -> inv.getArgument(0));
        when(tenants.findById(tenantId)).thenReturn(Optional.of(new Tenant("Razão", "Adega", "39053344705",
                "America/Sao_Paulo")));

        Subscription trial = service.startTrial(tenantId);
        assertThat(trial.getStatus()).isEqualTo(SubscriptionStatus.TRIAL);

        when(subscriptions.findById(trial.getId())).thenReturn(Optional.of(trial));
        when(plans.findById(any())).thenReturn(Optional.of(pro));
        var changed = service.changePlan(trial.getId(), new ChangePlanRequest(UUID.randomUUID(), BillingCycle.MONTHLY));
        assertThat(changed.plan().code()).isEqualTo("PRO");

        when(gateway.charge(any(ChargeRequest.class))).thenReturn(new ChargeResult(false, "MANUAL-1", "ok"));
        when(payments.saveAndFlush(any(SubscriptionPayment.class))).thenAnswer(inv -> inv.getArgument(0));
        var payment = service.recordPayment(trial.getId(),
                new RecordPaymentRequest(new BigDecimal("249.00"), true, "REC-1"));
        assertThat(payment.status()).isEqualTo(PaymentStatus.PAID);
        verify(tenants).save(any(Tenant.class));

        var delinquent = service.markDelinquent(trial.getId());
        assertThat(delinquent.status()).isEqualTo(SubscriptionStatus.PAST_DUE);

        var reactivated = service.reactivate(trial.getId());
        assertThat(reactivated.status()).isEqualTo(SubscriptionStatus.ACTIVE);

        when(subscriptions.findAllWithPlan()).thenReturn(List.of(trial));
        when(tenants.count()).thenReturn(1L);
        var metrics = service.metrics();
        assertThat(metrics.mrr()).isEqualByComparingTo("249.00");
        assertThat(metrics.activeSubscriptions()).isEqualTo(1);

        trial.cancel();
        assertThatThrownBy(() -> service.changePlan(trial.getId(),
                new ChangePlanRequest(UUID.randomUUID(), BillingCycle.YEARLY)))
                .isInstanceOf(BusinessRuleException.class);
    }

    @Test
    void processOverdueMarksFailedAndSuspends() {
        Plan basic = new Plan("BASIC", "Basic", null, new BigDecimal("99.00"), new BigDecimal("990.00"),
                1, 5, false, false, false, false);
        Subscription subscription = new Subscription(tenantId, basic, now);
        SubscriptionPayment pending = new SubscriptionPayment(tenantId, subscription, new BigDecimal("99.00"),
                now.minusSeconds(60), "X");
        when(payments.findByStatusAndDueAtBefore(PaymentStatus.PENDING, now)).thenReturn(List.of(pending));
        when(tenants.findById(tenantId)).thenReturn(Optional.of(new Tenant("R", "T", "39053344705",
                "America/Sao_Paulo")));
        assertThat(service.processOverdue()).isEqualTo(1);
        assertThat(pending.getStatus()).isEqualTo(PaymentStatus.FAILED);
        assertThat(subscription.getStatus()).isEqualTo(SubscriptionStatus.PAST_DUE);
    }
}
