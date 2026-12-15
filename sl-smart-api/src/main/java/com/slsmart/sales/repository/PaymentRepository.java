package com.slsmart.sales.repository;

import com.slsmart.sales.domain.Payment;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface PaymentRepository extends JpaRepository<Payment, UUID> {

    Optional<Payment> findByIdAndTenantId(UUID id, UUID tenantId);

    Optional<Payment> findByExternalRef(String externalRef);

    Optional<Payment> findByTenantIdAndExternalRef(UUID tenantId, String externalRef);

    List<Payment> findBySaleId(UUID saleId);

    @Query("""
            select coalesce(sum(p.amount), 0) from Payment p
            where p.tenantId = :tenantId
              and p.status = com.slsmart.sales.domain.PaymentStatus.CONFIRMED
              and p.kind <> com.slsmart.sales.domain.PaymentKind.STORE_CREDIT
              and p.createdAt >= :from and p.createdAt < :to
              and (:storeId is null and function('app_store_allowed', p.sale.storeId) = true or p.sale.storeId = :storeId)
            """)
    BigDecimal confirmedInflows(@Param("tenantId") UUID tenantId, @Param("storeId") UUID storeId,
                                @Param("from") Instant from, @Param("to") Instant to);

    @Query("""
            select p.createdAt, p.kind, p.amount, p.sale.number
            from Payment p
            where p.tenantId = :tenantId
              and p.status = com.slsmart.sales.domain.PaymentStatus.CONFIRMED
              and p.kind <> com.slsmart.sales.domain.PaymentKind.STORE_CREDIT
              and p.createdAt >= :from and p.createdAt < :to
              and (:storeId is null and function('app_store_allowed', p.sale.storeId) = true or p.sale.storeId = :storeId)
            order by p.createdAt desc
            """)
    java.util.List<Object[]> listConfirmedInflows(@Param("tenantId") UUID tenantId, @Param("storeId") UUID storeId,
                                                  @Param("from") Instant from, @Param("to") Instant to,
                                                  Pageable pageable);

    @Query("""
            select p.kind, coalesce(sum(p.amount), 0), count(p)
            from Payment p
            where p.tenantId = :tenantId
              and p.status = com.slsmart.sales.domain.PaymentStatus.CONFIRMED
              and p.createdAt >= :from and p.createdAt < :to
              and (:storeId is null and function('app_store_allowed', p.sale.storeId) = true or p.sale.storeId = :storeId)
            group by p.kind
            """)
    List<Object[]> confirmedByKind(@Param("tenantId") UUID tenantId, @Param("storeId") UUID storeId,
                                   @Param("from") Instant from, @Param("to") Instant to);
}
