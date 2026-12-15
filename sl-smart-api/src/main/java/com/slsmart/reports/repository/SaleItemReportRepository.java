package com.slsmart.reports.repository;

import com.slsmart.sales.domain.SaleItem;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface SaleItemReportRepository extends JpaRepository<SaleItem, UUID> {

    @Query("""
            select i.displayName, coalesce(sum(i.lineTotal), 0), count(i)
            from SaleItem i
            where i.sale.tenantId = :tenantId
              and i.sale.status = com.slsmart.sales.domain.SaleStatus.COMPLETED
              and i.sale.createdAt >= :from and i.sale.createdAt < :to
              and (:storeId is null and function('app_store_allowed', i.sale.storeId) = true or i.sale.storeId = :storeId)
            group by i.displayName
            order by sum(i.lineTotal) desc
            """)
    List<Object[]> soldByProduct(@Param("tenantId") UUID tenantId, @Param("storeId") UUID storeId,
                                 @Param("from") Instant from, @Param("to") Instant to, Pageable pageable);

    @Query("""
            select i.displayName,
                   coalesce(sum(i.lineTotal), 0),
                   coalesce(sum(i.quantity), 0),
                   coalesce(sum(i.quantity * coalesce(b.avgCost, 0)), 0)
            from SaleItem i
            left join com.slsmart.inventory.domain.StockBalance b
              on b.variantId = i.variantId and b.storeId = i.sale.storeId and b.tenantId = i.sale.tenantId
            where i.sale.tenantId = :tenantId
              and i.sale.status = com.slsmart.sales.domain.SaleStatus.COMPLETED
              and i.sale.createdAt >= :from and i.sale.createdAt < :to
              and (:storeId is null and function('app_store_allowed', i.sale.storeId) = true or i.sale.storeId = :storeId)
            group by i.displayName
            order by sum(i.lineTotal) desc
            """)
    List<Object[]> marginByProduct(@Param("tenantId") UUID tenantId, @Param("storeId") UUID storeId,
                                   @Param("from") Instant from, @Param("to") Instant to, Pageable pageable);

    @Query(value = """
            select i2.variant_id, i2.display_name, count(*) as times
            from sale_item i1
            join sale_item i2 on i2.sale_id = i1.sale_id and i2.variant_id <> i1.variant_id
            join sale s on s.id = i1.sale_id
            where s.tenant_id = :tenantId
              and s.status = 'COMPLETED'
              and i1.variant_id = :variantId
              and s.created_at >= :since
              and (:storeId is null and app_store_allowed(s.store_id) or s.store_id = :storeId)
            group by i2.variant_id, i2.display_name
            order by times desc
            limit 5
            """, nativeQuery = true)
    List<Object[]> frequentlyTogether(@Param("tenantId") UUID tenantId, @Param("storeId") UUID storeId,
                                      @Param("variantId") UUID variantId, @Param("since") java.time.Instant since);
}
