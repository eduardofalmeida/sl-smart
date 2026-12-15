package com.slsmart.inventory.repository;

import com.slsmart.inventory.domain.CountStatus;
import com.slsmart.inventory.domain.StockCount;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface StockCountRepository extends JpaRepository<StockCount, UUID> {

    Page<StockCount> findByStoreId(UUID storeId, Pageable pageable);

    Page<StockCount> findByStoreIdAndStatus(UUID storeId, CountStatus status, Pageable pageable);

    @Query("select c from StockCount c left join fetch c.items where c.id = :id and c.tenantId = :tenantId")
    Optional<StockCount> findByIdAndTenantId(@Param("id") UUID id, @Param("tenantId") UUID tenantId);
}
