package com.slsmart.dining.repository;

import com.slsmart.dining.domain.Tab;
import com.slsmart.dining.domain.TabStatus;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import jakarta.persistence.LockModeType;

public interface TabRepository extends JpaRepository<Tab, UUID> {

    Optional<Tab> findByIdAndStoreId(UUID id, UUID storeId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select t from Tab t where t.id = :id")
    Optional<Tab> lockById(@Param("id") UUID id);

    List<Tab> findByStoreIdAndStatusIn(UUID storeId, List<TabStatus> statuses);

    /** Comandas da mesa no estado pedido, da mais antiga para a mais nova (D-125). */
    List<Tab> findByDiningTableIdAndStatusInOrderByCreatedAtAsc(UUID tableId, List<TabStatus> statuses);

    long countByDiningTableIdAndStatus(UUID tableId, TabStatus status);

    Page<Tab> findByStoreId(UUID storeId, Pageable pageable);

    Page<Tab> findByStoreIdAndStatus(UUID storeId, TabStatus status, Pageable pageable);

    @Query("""
            select count(t) from Tab t
            where t.tenantId = :tenantId
              and t.status in (com.slsmart.dining.domain.TabStatus.OPEN,
                               com.slsmart.dining.domain.TabStatus.AWAITING_PAYMENT)
              and (:storeId is null and function('app_store_allowed', t.storeId) = true or t.storeId = :storeId)
            """)
    long countOpen(@Param("tenantId") UUID tenantId, @Param("storeId") UUID storeId);
}
