package com.slsmart.finance.repository;

import com.slsmart.finance.domain.AccountPayable;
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

public interface AccountPayableRepository extends JpaRepository<AccountPayable, UUID> {

    Optional<AccountPayable> findByIdAndTenantId(UUID id, UUID tenantId);

    Page<AccountPayable> findByStoreIdAndStatus(UUID storeId, AccountStatus status, Pageable pageable);

    Page<AccountPayable> findByStoreId(UUID storeId, Pageable pageable);

    @Query("""
            select coalesce(sum(a.paidAmount), 0) from AccountPayable a
            where a.tenantId = :tenantId and a.status = 'SETTLED'
              and a.settledAt >= :from and a.settledAt < :to
              and (:storeId is null and function('app_store_allowed', a.storeId) = true or a.storeId = :storeId)
              and (:kind is null or a.categoryId in (
                    select c.id from FinancialCategory c where c.tenantId = :tenantId and c.kind = :kind))
            """)
    BigDecimal settledBetween(@Param("tenantId") UUID tenantId, @Param("storeId") UUID storeId,
                              @Param("from") Instant from, @Param("to") Instant to,
                              @Param("kind") com.slsmart.finance.domain.CategoryKind kind);

    @Query("""
            select coalesce(sum(a.amount - a.paidAmount), 0) from AccountPayable a
            where a.tenantId = :tenantId and a.status = 'OPEN'
              and (:storeId is null and function('app_store_allowed', a.storeId) = true or a.storeId = :storeId)
            """)
    BigDecimal openRemaining(@Param("tenantId") UUID tenantId, @Param("storeId") UUID storeId);

    @Query("""
            select a from AccountPayable a
            where a.tenantId = :tenantId
              and a.createdAt >= :from and a.createdAt < :to
              and (:storeId is null and function('app_store_allowed', a.storeId) = true or a.storeId = :storeId)
            order by a.dueDate
            """)
    java.util.List<AccountPayable> listInPeriod(@Param("tenantId") UUID tenantId, @Param("storeId") UUID storeId,
                                                @Param("from") Instant from, @Param("to") Instant to,
                                                Pageable pageable);

    @Query("""
            select a.dueDate, coalesce(sum(a.amount - a.paidAmount), 0), count(a)
            from AccountPayable a
            where a.tenantId = :tenantId and a.status = 'OPEN'
              and (:storeId is null and function('app_store_allowed', a.storeId) = true or a.storeId = :storeId)
            group by a.dueDate
            """)
    java.util.List<Object[]> openAmountsByDueDate(@Param("tenantId") UUID tenantId, @Param("storeId") UUID storeId);

    @Query("""
            select c.name, c.kind, coalesce(sum(a.paidAmount), 0)
            from AccountPayable a, com.slsmart.finance.domain.FinancialCategory c
            where a.categoryId = c.id and a.tenantId = :tenantId and a.status = 'SETTLED'
              and a.settledAt >= :from and a.settledAt < :to
              and (:storeId is null and function('app_store_allowed', a.storeId) = true or a.storeId = :storeId)
            group by c.name, c.kind
            order by sum(a.paidAmount) desc
            """)
    java.util.List<Object[]> settledByCategory(@Param("tenantId") UUID tenantId, @Param("storeId") UUID storeId,
                                               @Param("from") Instant from, @Param("to") Instant to);

    @Query("""
            select a.settledAt, a.description, a.paidAmount
            from AccountPayable a
            where a.tenantId = :tenantId and a.status = 'SETTLED'
              and a.settledAt >= :from and a.settledAt < :to
              and (:storeId is null and function('app_store_allowed', a.storeId) = true or a.storeId = :storeId)
            order by a.settledAt desc
            """)
    java.util.List<Object[]> settledLines(@Param("tenantId") UUID tenantId, @Param("storeId") UUID storeId,
                                          @Param("from") Instant from, @Param("to") Instant to, Pageable pageable);

    @Query("""
            select a from AccountPayable a
            where a.storeId = :storeId
              and (:status is null or a.status = :status)
              and (:overdue = false or (a.status = com.slsmart.finance.domain.AccountStatus.OPEN and a.dueDate < :today))
              and (:search is null or lower(a.description) like :search
                   or a.supplierId in (select s.id from com.slsmart.inventory.domain.Supplier s
                        where s.tenantId = a.tenantId and lower(s.name) like :search))
            """)
    Page<AccountPayable> filter(@Param("storeId") UUID storeId, @Param("status") AccountStatus status,
                                @Param("overdue") boolean overdue, @Param("today") LocalDate today,
                                @Param("search") String search, Pageable pageable);
}
