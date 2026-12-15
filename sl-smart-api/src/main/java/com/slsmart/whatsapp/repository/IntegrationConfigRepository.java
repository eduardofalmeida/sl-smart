package com.slsmart.whatsapp.repository;

import com.slsmart.whatsapp.domain.IntegrationConfig;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface IntegrationConfigRepository extends JpaRepository<IntegrationConfig, UUID> {

    Optional<IntegrationConfig> findByStoreIdAndKind(UUID storeId, String kind);
}
