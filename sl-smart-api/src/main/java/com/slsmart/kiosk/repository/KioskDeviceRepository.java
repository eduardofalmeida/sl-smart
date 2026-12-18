package com.slsmart.kiosk.repository;

import com.slsmart.kiosk.domain.KioskDevice;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface KioskDeviceRepository extends JpaRepository<KioskDevice, UUID> {

    Optional<KioskDevice> findByTokenHash(String tokenHash);

    Optional<KioskDevice> findByIdAndStoreId(UUID id, UUID storeId);

    List<KioskDevice> findByStoreIdOrderByCreatedAtDesc(UUID storeId);

    long countByStoreIdAndRevokedAtIsNull(UUID storeId);
}
