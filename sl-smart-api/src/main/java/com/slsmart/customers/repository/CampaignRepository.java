package com.slsmart.customers.repository;

import com.slsmart.customers.domain.Campaign;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

public interface CampaignRepository extends JpaRepository<Campaign, UUID> {

    Optional<Campaign> findByIdAndTenantId(UUID id, UUID tenantId);

    Page<Campaign> findByTenantId(UUID tenantId, Pageable pageable);
}
