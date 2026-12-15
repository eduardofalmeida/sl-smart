package com.slsmart.catalog.repository;

import com.slsmart.catalog.domain.Product;
import com.slsmart.catalog.domain.ProductType;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface ProductRepository extends JpaRepository<Product, UUID>, JpaSpecificationExecutor<Product> {

    Optional<Product> findByIdAndTenantId(UUID id, UUID tenantId);

    Optional<Product> findByTenantIdAndNameIgnoreCase(UUID tenantId, String name);

    List<Product> findAllByTenantIdAndIdIn(UUID tenantId, Collection<UUID> ids);

    @Query("select distinct p from Product p left join fetch p.variants where p.tenantId = :tenantId and p.type = :type")
    List<Product> findAllWithVariants(@Param("tenantId") UUID tenantId, @Param("type") ProductType type);

    @Query("""
            select count(p) > 0 from Product p
            where p.tenantId = :tenantId and lower(p.name) = lower(:name) and (:ignoreId is null or p.id <> :ignoreId)
            """)
    boolean nameInUse(@Param("tenantId") UUID tenantId, @Param("name") String name, @Param("ignoreId") UUID ignoreId);

    long countByTenantIdAndCategoryIdIn(UUID tenantId, Collection<UUID> categoryIds);

    @Query("""
            select p.categoryId, count(p) from Product p
            where p.tenantId = :tenantId group by p.categoryId
            """)
    List<Object[]> countByCategory(@Param("tenantId") UUID tenantId);
}
