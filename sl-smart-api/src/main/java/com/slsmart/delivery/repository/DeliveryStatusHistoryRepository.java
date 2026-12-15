package com.slsmart.delivery.repository;

import com.slsmart.delivery.domain.DeliveryStatusHistory;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface DeliveryStatusHistoryRepository extends JpaRepository<DeliveryStatusHistory, UUID> {

    List<DeliveryStatusHistory> findByOrderIdOrderByCreatedAtAsc(UUID orderId);
}
