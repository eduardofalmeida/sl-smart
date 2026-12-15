package com.slsmart.inventory.repository;

import com.slsmart.inventory.domain.StockMovement;
import com.slsmart.inventory.domain.StockReason;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface StockMovementRepository extends JpaRepository<StockMovement, UUID>,
        JpaSpecificationExecutor<StockMovement> {

    Page<StockMovement> findByStoreId(UUID storeId, Pageable pageable);

    Page<StockMovement> findByStoreIdAndVariantId(UUID storeId, UUID variantId, Pageable pageable);

    Page<StockMovement> findByStoreIdAndReason(UUID storeId, StockReason reason, Pageable pageable);

    Page<StockMovement> findByStoreIdAndVariantIdAndReason(UUID storeId, UUID variantId, StockReason reason,
                                                           Pageable pageable);

    @Query("""
            select coalesce(sum(m.quantity * coalesce(m.unitCost, 0)), 0) from StockMovement m
            where m.tenantId = :tenantId and m.reason = com.slsmart.inventory.domain.StockReason.LOSS
              and m.createdAt >= :from and m.createdAt < :to
              and (:storeId is null and function('app_store_allowed', m.storeId) = true or m.storeId = :storeId)
            """)
    BigDecimal lossesBetween(@Param("tenantId") UUID tenantId, @Param("storeId") UUID storeId,
                             @Param("from") Instant from, @Param("to") Instant to);
}
