package com.slsmart.experience.repository;

import com.slsmart.experience.domain.PushSubscription;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface PushSubscriptionRepository extends JpaRepository<PushSubscription, UUID> {

    Optional<PushSubscription> findByTenantIdAndEndpoint(UUID tenantId, String endpoint);

    List<PushSubscription> findByStoreIdAndActiveTrue(UUID storeId);
}
