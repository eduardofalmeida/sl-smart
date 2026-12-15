package com.slsmart.delivery.repository;

import com.slsmart.delivery.domain.DeliveryZone;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface DeliveryZoneRepository extends JpaRepository<DeliveryZone, UUID> {

    List<DeliveryZone> findByStoreIdOrderBySortOrderAscNameAsc(UUID storeId);

    Optional<DeliveryZone> findByIdAndStoreId(UUID id, UUID storeId);

    boolean existsByStoreIdAndNameIgnoreCase(UUID storeId, String name);

    boolean existsByStoreIdAndNameIgnoreCaseAndIdNot(UUID storeId, String name, UUID id);
}
