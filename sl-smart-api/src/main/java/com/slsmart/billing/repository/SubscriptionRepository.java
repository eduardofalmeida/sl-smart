package com.slsmart.billing.repository;

import com.slsmart.billing.domain.Subscription;
import com.slsmart.billing.domain.SubscriptionStatus;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

public interface SubscriptionRepository extends JpaRepository<Subscription, UUID> {

    Optional<Subscription> findByTenantId(UUID tenantId);

    List<Subscription> findByStatus(SubscriptionStatus status);

    @Query("select s from Subscription s join fetch s.plan")
    List<Subscription> findAllWithPlan();
}
