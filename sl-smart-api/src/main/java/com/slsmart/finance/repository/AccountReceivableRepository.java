package com.slsmart.finance.repository;

import com.slsmart.finance.domain.AccountReceivable;
import com.slsmart.finance.domain.AccountStatus;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface AccountReceivableRepository extends JpaRepository<AccountReceivable, UUID> {

    Optional<AccountReceivable> findByIdAndTenantId(UUID id, UUID tenantId);

    Optional<AccountReceivable> findBySaleId(UUID saleId);

    Page<AccountReceivable> findByStoreIdAndStatus(UUID storeId, AccountStatus status, Pageable pageable);

    Page<AccountReceivable> findByStoreId(UUID storeId, Pageable pageable);

    Page<AccountReceivable> findByCustomerId(UUID customerId, Pageable pageable);

    @Query("""
            select coalesce(sum(a.paidAmount), 0) from AccountReceivable a
            where a.tenantId = :tenantId and a.status = 'SETTLED'
              and a.settledAt >= :from and a.settledAt < :to
              and (:storeId is null and function('app_store_allowed', a.storeId) = true or a.storeId = :storeId)
            """)
    BigDecimal settledBetween(@Param("tenantId") UUID tenantId, @Param("storeId") UUID storeId,
                              @Param("from") Instant from, @Param("to") Instant to);

    @Query("""
            select coalesce(sum(a.amount - a.paidAmount), 0) from AccountReceivable a
            where a.tenantId = :tenantId and a.status = 'OPEN'
              and (:storeId is null and function('app_store_allowed', a.storeId) = true or a.storeId = :storeId)
            """)
    BigDecimal openRemaining(@Param("tenantId") UUID tenantId, @Param("storeId") UUID storeId);

    @Query("""
            select a from AccountReceivable a
            where a.tenantId = :tenantId
              and a.createdAt >= :from and a.createdAt < :to
              and (:storeId is null and function('app_store_allowed', a.storeId) = true or a.storeId = :storeId)
            order by a.dueDate
            """)
    java.util.List<AccountReceivable> listInPeriod(@Param("tenantId") UUID tenantId, @Param("storeId") UUID storeId,
                                                   @Param("from") Instant from, @Param("to") Instant to,
                                                   Pageable pageable);

    @Query("""
            select a.dueDate, coalesce(sum(a.amount - a.paidAmount), 0), count(a)
            from AccountReceivable a
            where a.tenantId = :tenantId and a.status = 'OPEN'
              and (:storeId is null and function('app_store_allowed', a.storeId) = true or a.storeId = :storeId)
            group by a.dueDate
            """)
    java.util.List<Object[]> openAmountsByDueDate(@Param("tenantId") UUID tenantId, @Param("storeId") UUID storeId);

    @Query("""
            select a.customerId, coalesce(sum(a.amount - a.paidAmount), 0)
            from AccountReceivable a
            where a.tenantId = :tenantId and a.status = 'OPEN'
              and (:storeId is null and function('app_store_allowed', a.storeId) = true or a.storeId = :storeId)
            group by a.customerId
            order by sum(a.amount - a.paidAmount) desc
            """)
    java.util.List<Object[]> openByCustomer(@Param("tenantId") UUID tenantId, @Param("storeId") UUID storeId,
                                            Pageable pageable);

    @Query("""
            select a.settledAt, a.description, a.paidAmount
            from AccountReceivable a
            where a.tenantId = :tenantId and a.status = 'SETTLED'
              and a.settledAt >= :from and a.settledAt < :to
              and (:storeId is null and function('app_store_allowed', a.storeId) = true or a.storeId = :storeId)
            order by a.settledAt desc
            """)
    java.util.List<Object[]> settledLines(@Param("tenantId") UUID tenantId, @Param("storeId") UUID storeId,
                                          @Param("from") Instant from, @Param("to") Instant to, Pageable pageable);

    @Query("""
            select a from AccountReceivable a
            where a.storeId = :storeId
              and (:status is null or a.status = :status)
              and (:overdue = false or (a.status = com.slsmart.finance.domain.AccountStatus.OPEN and a.dueDate < :today))
              and (:search is null or lower(a.description) like :search
                   or a.customerId in (select c.id from com.slsmart.customers.domain.Customer c
                        where c.tenantId = a.tenantId and lower(c.name) like :search))
            """)
    Page<AccountReceivable> filter(@Param("storeId") UUID storeId, @Param("status") AccountStatus status,
                                   @Param("overdue") boolean overdue, @Param("today") LocalDate today,
                                   @Param("search") String search, Pageable pageable);
}
