package com.slsmart.catalog.repository;

import com.slsmart.catalog.domain.StoreAvailability;
import java.util.Collection;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface StoreAvailabilityRepository extends JpaRepository<StoreAvailability, StoreAvailability.Key> {

    List<StoreAvailability> findAllByTenantIdAndStoreIdAndProductIdIn(UUID tenantId, UUID storeId,
                                                                      Collection<UUID> productIds);
}
