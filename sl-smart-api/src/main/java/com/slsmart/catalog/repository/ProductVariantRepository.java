package com.slsmart.catalog.repository;

import com.slsmart.catalog.domain.ProductType;
import com.slsmart.catalog.domain.ProductVariant;
import com.slsmart.catalog.dto.StockableVariant;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface ProductVariantRepository extends JpaRepository<ProductVariant, UUID> {

    String REF = """
            select new com.slsmart.catalog.repository.VariantRef(v.id, p.id, p.name, v.name, v.code, p.unit, p.type,
                p.sellable, p.trackStock, p.active, v.active, v.salePrice, v.costPrice)
            from ProductVariant v join v.product p
            """;

    @Query(REF + " where v.tenantId = :tenantId and v.id in :ids")
    List<VariantRef> findRefs(@Param("tenantId") UUID tenantId, @Param("ids") Collection<UUID> ids);

    @Query(REF + " where v.tenantId = :tenantId and p.id in :productIds order by p.name, v.sortOrder")
    List<VariantRef> findRefsByProducts(@Param("tenantId") UUID tenantId,
                                        @Param("productIds") Collection<UUID> productIds);

    /** Seletor de variações (combos, receitas, promoções e estoque). */
    @Query(value = REF + """
             where v.tenantId = :tenantId
               and (:search is null or lower(p.name) like :search or lower(v.name) like :search
                    or lower(v.code) like :search)
               and (:type is null or p.type = :type)
               and (:sellable is null or p.sellable = :sellable)
               and (:trackStock is null or p.trackStock = :trackStock)
               and (:activeOnly = false or (p.active = true and v.active = true))
               and (:excludeProductId is null or p.id <> :excludeProductId)
             order by p.name, v.sortOrder
            """,
            countQuery = """
            select count(v) from ProductVariant v join v.product p
             where v.tenantId = :tenantId
               and (:search is null or lower(p.name) like :search or lower(v.name) like :search
                    or lower(v.code) like :search)
               and (:type is null or p.type = :type)
               and (:sellable is null or p.sellable = :sellable)
               and (:trackStock is null or p.trackStock = :trackStock)
               and (:activeOnly = false or (p.active = true and v.active = true))
               and (:excludeProductId is null or p.id <> :excludeProductId)
            """)
    Page<VariantRef> search(@Param("tenantId") UUID tenantId, @Param("search") String search,
                            @Param("type") ProductType type, @Param("sellable") Boolean sellable,
                            @Param("trackStock") Boolean trackStock, @Param("activeOnly") boolean activeOnly,
                            @Param("excludeProductId") UUID excludeProductId, Pageable pageable);

    String STOCKABLE = """
            select new com.slsmart.catalog.dto.StockableVariant(v.id, p.id, p.name, v.name, v.code, p.unit,
                p.trackStock, p.minStock, v.costPrice, p.active, v.active)
            from ProductVariant v join v.product p
            """;

    @Query(STOCKABLE + " where v.tenantId = :tenantId and v.id = :id")
    Optional<StockableVariant> findStockable(@Param("tenantId") UUID tenantId, @Param("id") UUID id);

    @Query(STOCKABLE + " where v.tenantId = :tenantId and v.id in :ids")
    List<StockableVariant> findStockableByIds(@Param("tenantId") UUID tenantId, @Param("ids") Collection<UUID> ids);

    @Query(value = STOCKABLE + """
             where v.tenantId = :tenantId and p.trackStock = true
               and (:search is null or lower(p.name) like :search or lower(v.name) like :search
                    or lower(v.code) like :search)
             order by p.name, v.sortOrder
            """,
            countQuery = """
            select count(v) from ProductVariant v join v.product p
             where v.tenantId = :tenantId and p.trackStock = true
               and (:search is null or lower(p.name) like :search or lower(v.name) like :search
                    or lower(v.code) like :search)
            """)
    Page<StockableVariant> searchTracked(@Param("tenantId") UUID tenantId, @Param("search") String search,
                                         Pageable pageable);

    @Query("select v from ProductVariant v join fetch v.product p where v.id = :id")
    Optional<ProductVariant> findWithProduct(@Param("id") UUID id);

    @Query("select v from ProductVariant v join fetch v.product p where v.tenantId = :tenantId and v.id in :ids")
    List<ProductVariant> findWithProductByIds(@Param("tenantId") UUID tenantId, @Param("ids") Collection<UUID> ids);

    String STORE_ITEMS_WHERE = """
             where v.tenantId = :tenantId and v.active = true and p.active = true and p.sellable = true
               and exists (select 1 from Category c where c.id = p.categoryId and c.active = true
                           and (c.parentId is null
                                or exists (select 1 from Category pc where pc.id = c.parentId and pc.active = true)))
               and not exists (select 1 from StoreAvailability a
                               where a.storeId = :storeId and a.productId = p.id and a.available = false)
               and (:allCategories = true or p.categoryId in :categoryIds)
               and (:search is null or lower(p.name) like :search or lower(v.name) like :search
                    or lower(v.code) like :search
                    or exists (select 1 from ProductVariant bv join bv.barcodes b where bv.id = v.id and b.code = :barcode))
            """;

    /**
     * Itens vendáveis na loja: produto e variação ativos, categoria (e categoria-mãe) ativa e produto não
     * desabilitado na loja.
     */
    @Query(value = "select v from ProductVariant v join fetch v.product p" + STORE_ITEMS_WHERE
            + " order by p.name, v.sortOrder",
            countQuery = "select count(v) from ProductVariant v join v.product p" + STORE_ITEMS_WHERE)
    Page<ProductVariant> findStoreItems(@Param("tenantId") UUID tenantId, @Param("storeId") UUID storeId,
                                        @Param("allCategories") boolean allCategories,
                                        @Param("categoryIds") Collection<UUID> categoryIds,
                                        @Param("search") String search, @Param("barcode") String barcode,
                                        Pageable pageable);

    @Query("""
            select count(v) > 0 from ProductVariant v
            where v.tenantId = :tenantId and lower(v.code) = lower(:code)
              and (:productId is null or v.product.id <> :productId)
            """)
    boolean codeInUseByOtherProduct(@Param("tenantId") UUID tenantId, @Param("code") String code,
                                    @Param("productId") UUID productId);

    @Query("""
            select b.code from ProductVariant v join v.barcodes b
            where v.tenantId = :tenantId and b.code in :codes and (:productId is null or v.product.id <> :productId)
            """)
    List<String> barcodesInUseByOtherProducts(@Param("tenantId") UUID tenantId, @Param("codes") Collection<String> codes,
                                              @Param("productId") UUID productId);

    @Query("""
            select v.id from ProductVariant v join v.barcodes b where v.tenantId = :tenantId and b.code = :code
            """)
    List<UUID> findIdsByBarcode(@Param("tenantId") UUID tenantId, @Param("code") String code);

    @Query("""
            select v.id from ProductVariant v
            where v.tenantId = :tenantId and lower(v.code) = lower(:code)
            """)
    List<UUID> findIdsByCode(@Param("tenantId") UUID tenantId, @Param("code") String code);

    @Query("select distinct r.variant.id from RecipeItem r where r.tenantId = :tenantId and r.variant.id in :ids")
    List<UUID> withRecipe(@Param("tenantId") UUID tenantId, @Param("ids") Collection<UUID> ids);

    /** Produtos (exceto o informado) cuja receita usa alguma das variações. */
    @Query("""
            select distinct r.variant.product.name from RecipeItem r
            where r.tenantId = :tenantId and r.ingredientVariantId in :ids
              and (:productId is null or r.variant.product.id <> :productId)
            """)
    List<String> productsUsingAsIngredient(@Param("tenantId") UUID tenantId, @Param("ids") Collection<UUID> ids,
                                           @Param("productId") UUID productId);

    @Query("""
            select distinct c.comboProduct.name from ComboItem c
            where c.tenantId = :tenantId and c.variantId in :ids
            """)
    List<String> combosUsing(@Param("tenantId") UUID tenantId, @Param("ids") Collection<UUID> ids);

    @Query("""
            select distinct t.rule.name from PriceRuleTarget t
            where t.tenantId = :tenantId and t.variantId in :ids
            """)
    List<String> priceRulesTargeting(@Param("tenantId") UUID tenantId, @Param("ids") Collection<UUID> ids);

    @Query("""
            select distinct t.rule.name from PriceRuleTarget t
            where t.tenantId = :tenantId and t.productId = :productId
            """)
    List<String> priceRulesTargetingProduct(@Param("tenantId") UUID tenantId, @Param("productId") UUID productId);

    /** Vendas, comandas, delivery, documentos de estoque ou saldo diferente de zero. */
    @Query(value = """
            select exists (
                select 1 from sale_item where tenant_id = :tenantId and variant_id in (:ids)
                union all select 1 from tab_item where tenant_id = :tenantId and variant_id in (:ids)
                union all select 1 from delivery_order_item where tenant_id = :tenantId and variant_id in (:ids)
                union all select 1 from stock_movement where tenant_id = :tenantId and variant_id in (:ids)
                union all select 1 from stock_lot where tenant_id = :tenantId and variant_id in (:ids)
                union all select 1 from stock_transfer_item where tenant_id = :tenantId and variant_id in (:ids)
                union all select 1 from stock_count_item where tenant_id = :tenantId and variant_id in (:ids)
                union all select 1 from purchase_order_item where tenant_id = :tenantId and variant_id in (:ids)
                union all select 1 from stock_balance where tenant_id = :tenantId and variant_id in (:ids)
                    and (quantity <> 0 or reserved_quantity <> 0)
            )
            """, nativeQuery = true)
    boolean hasOperationalHistory(@Param("tenantId") UUID tenantId, @Param("ids") Collection<UUID> ids);

    @Modifying(flushAutomatically = true)
    @Query(value = "delete from pos_favorite where tenant_id = :tenantId and variant_id in (:ids)", nativeQuery = true)
    void deleteFavorites(@Param("tenantId") UUID tenantId, @Param("ids") Collection<UUID> ids);

    /** Saldo zerado não é histórico: some junto com o produto para a chave estrangeira não impedir a exclusão. */
    @Modifying(flushAutomatically = true)
    @Query(value = """
            delete from stock_balance
             where tenant_id = :tenantId and variant_id in (:ids)
               and quantity = 0 and reserved_quantity = 0
            """, nativeQuery = true)
    void deleteIdleBalances(@Param("tenantId") UUID tenantId, @Param("ids") Collection<UUID> ids);
}
