package com.slsmart.inventory.repository;

import com.slsmart.inventory.domain.StockTransfer;
import com.slsmart.inventory.domain.TransferStatus;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface StockTransferRepository extends JpaRepository<StockTransfer, UUID> {

    @Query("""
            select t from StockTransfer t
            where t.tenantId = :tenantId
              and (t.originStoreId = :storeId or t.destinationStoreId = :storeId)
              and (:status is null or t.status = :status)
            """)
    Page<StockTransfer> search(@Param("tenantId") UUID tenantId, @Param("storeId") UUID storeId,
                               @Param("status") TransferStatus status, Pageable pageable);

    @Query("select t from StockTransfer t left join fetch t.items where t.id = :id and t.tenantId = :tenantId")
    Optional<StockTransfer> findByIdAndTenantId(@Param("id") UUID id, @Param("tenantId") UUID tenantId);
}
