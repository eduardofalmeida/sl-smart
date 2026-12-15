package com.slsmart.finance.repository;

import com.slsmart.finance.domain.AccountStatus;
import com.slsmart.finance.domain.Commission;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface CommissionRepository extends JpaRepository<Commission, UUID> {

    Optional<Commission> findByIdAndTenantId(UUID id, UUID tenantId);

    Optional<Commission> findBySaleId(UUID saleId);

    Page<Commission> findByStoreIdAndStatus(UUID storeId, AccountStatus status, Pageable pageable);

    Page<Commission> findByStoreId(UUID storeId, Pageable pageable);

    @Query("""
            select coalesce(sum(c.amount), 0) from Commission c
            where c.tenantId = :tenantId and c.status = 'SETTLED'
              and c.settledAt >= :from and c.settledAt < :to
              and (:storeId is null and function('app_store_allowed', c.storeId) = true or c.storeId = :storeId)
            """)
    BigDecimal settledBetween(@Param("tenantId") UUID tenantId, @Param("storeId") UUID storeId,
                              @Param("from") Instant from, @Param("to") Instant to);

    @Query("""
            select c from Commission c
            where c.tenantId = :tenantId
              and c.createdAt >= :from and c.createdAt < :to
              and (:storeId is null and function('app_store_allowed', c.storeId) = true or c.storeId = :storeId)
            order by c.createdAt desc
            """)
    java.util.List<Commission> listInPeriod(@Param("tenantId") UUID tenantId, @Param("storeId") UUID storeId,
                                            @Param("from") Instant from, @Param("to") Instant to,
                                            Pageable pageable);

    @Query("""
            select c.settledAt, c.operatorId, c.amount
            from Commission c
            where c.tenantId = :tenantId and c.status = 'SETTLED'
              and c.settledAt >= :from and c.settledAt < :to
              and (:storeId is null and function('app_store_allowed', c.storeId) = true or c.storeId = :storeId)
            order by c.settledAt desc
            """)
    java.util.List<Object[]> settledLines(@Param("tenantId") UUID tenantId, @Param("storeId") UUID storeId,
                                          @Param("from") Instant from, @Param("to") Instant to, Pageable pageable);

    @Query("""
            select c from Commission c
            where c.storeId = :storeId
              and (:status is null or c.status = :status)
              and (:search is null or c.operatorId in (select u.id from com.slsmart.identity.domain.AppUser u
                    where u.tenantId = c.tenantId and lower(u.fullName) like :search))
            """)
    Page<Commission> filter(@Param("storeId") UUID storeId, @Param("status") AccountStatus status,
                            @Param("search") String search, Pageable pageable);
}
