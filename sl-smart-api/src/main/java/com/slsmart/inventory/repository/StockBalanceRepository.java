package com.slsmart.inventory.repository;

import com.slsmart.inventory.domain.StockBalance;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import jakarta.persistence.LockModeType;

public interface StockBalanceRepository extends JpaRepository<StockBalance, UUID> {

    Optional<StockBalance> findByStoreIdAndVariantId(UUID storeId, UUID variantId);

    List<StockBalance> findByStoreIdAndVariantIdIn(UUID storeId, Collection<UUID> variantIds);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select b from StockBalance b where b.storeId = :storeId and b.variantId = :variantId")
    Optional<StockBalance> lock(@Param("storeId") UUID storeId, @Param("variantId") UUID variantId);

    @Modifying(flushAutomatically = true)
    @Query(value = """
            insert into stock_balance (id, tenant_id, store_id, variant_id, quantity, reserved_quantity, avg_cost,
                                       created_at, updated_at, version)
            values (:id, :tenantId, :storeId, :variantId, 0, 0, 0, :at, :at, 0)
            on conflict (tenant_id, store_id, variant_id) do nothing
            """, nativeQuery = true)
    void ensureExists(@Param("id") UUID id, @Param("tenantId") UUID tenantId, @Param("storeId") UUID storeId,
                      @Param("variantId") UUID variantId, @Param("at") Instant at);

    @Query("""
            select count(b) from StockBalance b
            join ProductVariant v on v.id = b.variantId
            where b.tenantId = :tenantId
              and v.product.trackStock = true
              and v.product.minStock is not null
              and b.quantity > 0 and b.quantity <= v.product.minStock
              and (:storeId is null and function('app_store_allowed', b.storeId) = true or b.storeId = :storeId)
            """)
    long countLowStock(@Param("tenantId") UUID tenantId, @Param("storeId") UUID storeId);

    @Query("""
            select count(b) from StockBalance b
            join ProductVariant v on v.id = b.variantId
            where b.tenantId = :tenantId
              and v.product.trackStock = true
              and b.quantity <= 0
              and (:storeId is null and function('app_store_allowed', b.storeId) = true or b.storeId = :storeId)
            """)
    long countStockouts(@Param("tenantId") UUID tenantId, @Param("storeId") UUID storeId);

    @Query("""
            select coalesce(sum(b.quantity * b.avgCost), 0) from StockBalance b
            where b.tenantId = :tenantId and (:storeId is null and function('app_store_allowed', b.storeId) = true or b.storeId = :storeId)
            """)
    BigDecimal inventoryValue(@Param("tenantId") UUID tenantId, @Param("storeId") UUID storeId);

    @Query("""
            select b from StockBalance b
            where b.tenantId = :tenantId and (:storeId is null and function('app_store_allowed', b.storeId) = true or b.storeId = :storeId)
            order by b.quantity asc
            """)
    List<StockBalance> listForReport(@Param("tenantId") UUID tenantId, @Param("storeId") UUID storeId,
                                     org.springframework.data.domain.Pageable pageable);

    @Query("""
            select b from StockBalance b
            join ProductVariant v on v.id = b.variantId
            where b.storeId = :storeId
              and v.product.trackStock = true
              and v.product.minStock is not null
              and b.quantity <= v.product.minStock
              and (:search is null or lower(v.product.name) like :search or lower(v.name) like :search)
            """)
    /** {@code search} já vem em minúsculas com curingas ({@code %termo%}), ou nulo para não filtrar. */
    org.springframework.data.domain.Page<StockBalance> lowStock(@Param("storeId") UUID storeId,
                                                                @Param("search") String search,
                                                                org.springframework.data.domain.Pageable pageable);

    @Query(value = """
            select v.id, p.name, v.name, b.quantity, p.min_stock
            from stock_balance b
            join product_variant v on v.id = b.variant_id
            join product p on p.id = v.product_id
            where b.tenant_id = :tenantId
              and (:storeId is null and app_store_allowed(b.store_id) or b.store_id = :storeId)
              and p.track_stock = true
              and p.min_stock is not null
              and b.quantity <= p.min_stock
            order by b.quantity asc
            """, nativeQuery = true)
    List<Object[]> replenishmentRows(@Param("tenantId") UUID tenantId, @Param("storeId") UUID storeId);
}
