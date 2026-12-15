package com.slsmart.cash.repository;

import com.slsmart.cash.domain.CashSession;
import com.slsmart.cash.domain.CashSessionStatus;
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

public interface CashSessionRepository extends JpaRepository<CashSession, UUID> {

    Optional<CashSession> findByIdAndStoreId(UUID id, UUID storeId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select s from CashSession s where s.id = :id")
    Optional<CashSession> lockById(@Param("id") UUID id);

    Optional<CashSession> findByRegisterIdAndStatus(UUID registerId, CashSessionStatus status);

    List<CashSession> findByOpenedByAndStatus(UUID openedBy, CashSessionStatus status);

    Optional<CashSession> findByStoreIdAndOpenedByAndStatus(UUID storeId, UUID openedBy, CashSessionStatus status);

    Optional<CashSession> findFirstByStoreIdAndStatusOrderByOpenedAtAsc(UUID storeId, CashSessionStatus status);

    Page<CashSession> findByStoreId(UUID storeId, Pageable pageable);

    Page<CashSession> findByStoreIdAndStatus(UUID storeId, CashSessionStatus status, Pageable pageable);

    @Query("""
            select count(s) from CashSession s
            where s.tenantId = :tenantId
              and s.status = com.slsmart.cash.domain.CashSessionStatus.OPEN
              and (:storeId is null and function('app_store_allowed', s.storeId) = true or s.storeId = :storeId)
            """)
    long countOpen(@Param("tenantId") UUID tenantId, @Param("storeId") UUID storeId);

    @Query("""
            select s from CashSession s
            where s.tenantId = :tenantId
              and s.openedAt >= :from and s.openedAt < :to
              and (:storeId is null and function('app_store_allowed', s.storeId) = true or s.storeId = :storeId)
            order by s.openedAt desc
            """)
    List<CashSession> listInPeriod(@Param("tenantId") UUID tenantId, @Param("storeId") UUID storeId,
                                   @Param("from") java.time.Instant from, @Param("to") java.time.Instant to,
                                   Pageable pageable);
}
