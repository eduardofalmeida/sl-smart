package com.slsmart.sales.repository;

import com.slsmart.sales.domain.Sale;
import com.slsmart.sales.domain.SaleStatus;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface SaleRepository extends JpaRepository<Sale, UUID> {

    Optional<Sale> findByIdAndStoreId(UUID id, UUID storeId);

    @Query("select s from Sale s left join fetch s.items i left join fetch i.addons where s.id = :id")
    Optional<Sale> findWithItems(@Param("id") UUID id);

    Page<Sale> findByStoreId(UUID storeId, Pageable pageable);

    Page<Sale> findByStoreIdAndStatus(UUID storeId, SaleStatus status, Pageable pageable);

    Page<Sale> findBySessionId(UUID sessionId, Pageable pageable);

    @Query("""
            select count(s), coalesce(sum(s.total), 0), max(s.createdAt)
            from Sale s
            where s.customerId = :customerId and s.status = com.slsmart.sales.domain.SaleStatus.COMPLETED
            """)
    List<Object[]> purchaseStats(@Param("customerId") UUID customerId);

    @Query("""
            select coalesce(sum(s.total), 0) from Sale s
            where s.tenantId = :tenantId
              and s.status = com.slsmart.sales.domain.SaleStatus.COMPLETED
              and s.createdAt >= :from and s.createdAt < :to
              and (:storeId is null and function('app_store_allowed', s.storeId) = true or s.storeId = :storeId)
            """)
    BigDecimal completedTotal(@Param("tenantId") UUID tenantId, @Param("storeId") UUID storeId,
                              @Param("from") Instant from, @Param("to") Instant to);

    /** Taxa de serviço das vendas concluídas no período (D-124). */
    @Query("""
            select coalesce(sum(s.serviceFeeAmount), 0) from Sale s
            where s.tenantId = :tenantId
              and s.status = com.slsmart.sales.domain.SaleStatus.COMPLETED
              and s.createdAt >= :from and s.createdAt < :to
              and (:storeId is null and function('app_store_allowed', s.storeId) = true or s.storeId = :storeId)
            """)
    BigDecimal completedServiceFees(@Param("tenantId") UUID tenantId, @Param("storeId") UUID storeId,
                                    @Param("from") Instant from, @Param("to") Instant to);

    /** Taxa de serviço das vendas concluídas da sessão de caixa (D-124). */
    @Query("""
            select coalesce(sum(s.serviceFeeAmount), 0) from Sale s
            where s.sessionId = :sessionId and s.status = com.slsmart.sales.domain.SaleStatus.COMPLETED
            """)
    BigDecimal serviceFeesInSession(@Param("sessionId") UUID sessionId);

    /** Por garçom: [waiterId, vendas, base (total sem a taxa), taxa], maior taxa primeiro (D-124). */
    @Query("""
            select s.waiterId, count(s), coalesce(sum(s.total - s.serviceFeeAmount), 0),
                   coalesce(sum(s.serviceFeeAmount), 0)
            from Sale s
            where s.tenantId = :tenantId
              and s.status = com.slsmart.sales.domain.SaleStatus.COMPLETED
              and s.serviceFeeAmount > 0
              and s.createdAt >= :from and s.createdAt < :to
              and (:storeId is null and function('app_store_allowed', s.storeId) = true or s.storeId = :storeId)
            group by s.waiterId
            order by coalesce(sum(s.serviceFeeAmount), 0) desc
            """)
    List<Object[]> serviceFeesByWaiter(@Param("tenantId") UUID tenantId, @Param("storeId") UUID storeId,
                                       @Param("from") Instant from, @Param("to") Instant to);

    @Query("""
            select count(s) from Sale s
            where s.tenantId = :tenantId
              and s.status = com.slsmart.sales.domain.SaleStatus.COMPLETED
              and s.createdAt >= :from and s.createdAt < :to
              and (:storeId is null and function('app_store_allowed', s.storeId) = true or s.storeId = :storeId)
            """)
    long completedCount(@Param("tenantId") UUID tenantId, @Param("storeId") UUID storeId,
                        @Param("from") Instant from, @Param("to") Instant to);

    @Query("""
            select extract(hour from s.createdAt), coalesce(sum(s.total), 0), count(s)
            from Sale s
            where s.tenantId = :tenantId
              and s.status = com.slsmart.sales.domain.SaleStatus.COMPLETED
              and s.createdAt >= :from and s.createdAt < :to
              and (:storeId is null and function('app_store_allowed', s.storeId) = true or s.storeId = :storeId)
            group by extract(hour from s.createdAt)
            order by extract(hour from s.createdAt)
            """)
    List<Object[]> completedByHour(@Param("tenantId") UUID tenantId, @Param("storeId") UUID storeId,
                                   @Param("from") Instant from, @Param("to") Instant to);

    @Query(value = """
            select case
                     when s.tab_id is null then 'PDV'
                     when t.type = 'DELIVERY' then 'DELIVERY'
                     else 'SALAO'
                   end,
                   coalesce(sum(s.total), 0),
                   count(*)
            from sale s
            left join tab t on t.id = s.tab_id
            where s.tenant_id = :tenantId
              and s.status = 'COMPLETED'
              and s.created_at >= :from and s.created_at < :to
              and (:storeId is null and app_store_allowed(s.store_id) or s.store_id = :storeId)
            group by 1
            """, nativeQuery = true)
    List<Object[]> completedByChannel(@Param("tenantId") UUID tenantId, @Param("storeId") UUID storeId,
                                      @Param("from") Instant from, @Param("to") Instant to);

    @Query("""
            select s.operatorId,
                   coalesce(sum(case when s.status = com.slsmart.sales.domain.SaleStatus.COMPLETED
                                     then s.total else 0 end), 0),
                   sum(case when s.status = com.slsmart.sales.domain.SaleStatus.CANCELLED then 1 else 0 end),
                   coalesce(sum(case when s.status = com.slsmart.sales.domain.SaleStatus.COMPLETED
                                     then s.discountAmount else 0 end), 0)
            from Sale s
            where s.tenantId = :tenantId
              and s.createdAt >= :from and s.createdAt < :to
              and (:storeId is null and function('app_store_allowed', s.storeId) = true or s.storeId = :storeId)
            group by s.operatorId
            """)
    List<Object[]> operatorStats(@Param("tenantId") UUID tenantId, @Param("storeId") UUID storeId,
                                 @Param("from") Instant from, @Param("to") Instant to);

    @Query("""
            select s from Sale s
            where s.tenantId = :tenantId
              and s.createdAt >= :from and s.createdAt < :to
              and (:storeId is null and function('app_store_allowed', s.storeId) = true or s.storeId = :storeId)
            order by s.createdAt desc
            """)
    List<Sale> listInPeriod(@Param("tenantId") UUID tenantId, @Param("storeId") UUID storeId,
                            @Param("from") Instant from, @Param("to") Instant to, Pageable pageable);
}
