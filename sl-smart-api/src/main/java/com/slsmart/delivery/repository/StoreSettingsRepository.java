package com.slsmart.delivery.repository;

import com.slsmart.delivery.domain.StoreSettings;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface StoreSettingsRepository extends JpaRepository<StoreSettings, UUID> {

    Optional<StoreSettings> findByStoreId(UUID storeId);
}
