package com.slsmart.catalog.repository;

import com.slsmart.catalog.domain.Category;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/** Todas as consultas filtram explicitamente por tenant, além do filtro do Hibernate e do RLS. */
public interface CategoryRepository extends JpaRepository<Category, UUID> {

    Optional<Category> findByIdAndTenantId(UUID id, UUID tenantId);

    List<Category> findAllByTenantId(UUID tenantId, Sort sort);

    List<Category> findAllByTenantIdAndIdIn(UUID tenantId, Collection<UUID> ids);

    List<Category> findAllByTenantIdAndParentId(UUID tenantId, UUID parentId);

    long countByTenantIdAndParentId(UUID tenantId, UUID parentId);

    @Query("""
            select count(c) > 0 from Category c
            where c.tenantId = :tenantId and lower(c.name) = lower(:name)
              and ((:parentId is null and c.parentId is null) or c.parentId = :parentId)
              and (:ignoreId is null or c.id <> :ignoreId)
            """)
    boolean nameInUse(@Param("tenantId") UUID tenantId, @Param("parentId") UUID parentId,
                      @Param("name") String name, @Param("ignoreId") UUID ignoreId);

    @Query("select count(t) from PriceRuleTarget t where t.tenantId = :tenantId and t.categoryId = :categoryId")
    long countPriceRuleTargets(@Param("tenantId") UUID tenantId, @Param("categoryId") UUID categoryId);
}
