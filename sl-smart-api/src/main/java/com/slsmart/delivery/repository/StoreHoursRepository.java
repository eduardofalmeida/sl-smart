package com.slsmart.delivery.repository;

import com.slsmart.delivery.domain.StoreHours;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface StoreHoursRepository extends JpaRepository<StoreHours, UUID> {

    List<StoreHours> findByStoreIdOrderByWeekday(UUID storeId);

    Optional<StoreHours> findByStoreIdAndWeekday(UUID storeId, int weekday);
}
