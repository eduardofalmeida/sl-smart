package com.slsmart.billing.repository;

import com.slsmart.billing.domain.PaymentStatus;
import com.slsmart.billing.domain.SubscriptionPayment;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface SubscriptionPaymentRepository extends JpaRepository<SubscriptionPayment, UUID> {

    List<SubscriptionPayment> findBySubscriptionIdOrderByDueAtDesc(UUID subscriptionId);

    List<SubscriptionPayment> findByStatusAndDueAtBefore(PaymentStatus status, Instant dueAt);

    java.util.Optional<SubscriptionPayment> findByReference(String reference);

    java.util.Optional<SubscriptionPayment> findByTenantIdAndReference(UUID tenantId, String reference);
}
