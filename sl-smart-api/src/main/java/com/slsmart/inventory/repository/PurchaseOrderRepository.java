package com.slsmart.inventory.repository;

import com.slsmart.inventory.domain.PurchaseOrder;
import com.slsmart.inventory.domain.PurchaseStatus;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface PurchaseOrderRepository extends JpaRepository<PurchaseOrder, UUID> {

    @Query("select o from PurchaseOrder o left join fetch o.items where o.id = :id and o.tenantId = :tenantId")
    Optional<PurchaseOrder> findByIdAndTenantId(@Param("id") UUID id, @Param("tenantId") UUID tenantId);

    Page<PurchaseOrder> findByStoreId(UUID storeId, Pageable pageable);

    Page<PurchaseOrder> findByStoreIdAndStatus(UUID storeId, PurchaseStatus status, Pageable pageable);
}
