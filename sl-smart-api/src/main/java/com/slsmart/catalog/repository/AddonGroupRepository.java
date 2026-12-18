package com.slsmart.catalog.repository;

import com.slsmart.catalog.domain.AddonGroup;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface AddonGroupRepository extends JpaRepository<AddonGroup, UUID> {

    Optional<AddonGroup> findByIdAndTenantId(UUID id, UUID tenantId);

    List<AddonGroup> findAllByTenantId(UUID tenantId, Sort sort);

    List<AddonGroup> findAllByTenantIdAndIdIn(UUID tenantId, Collection<UUID> ids);

    @Query("""
            select count(g) > 0 from AddonGroup g
            where g.tenantId = :tenantId and lower(g.name) = lower(:name) and (:ignoreId is null or g.id <> :ignoreId)
            """)
    boolean nameInUse(@Param("tenantId") UUID tenantId, @Param("name") String name, @Param("ignoreId") UUID ignoreId);

    @Query("""
            select l.groupId, count(p) from Product p join p.addonGroups l
            where p.tenantId = :tenantId group by l.groupId
            """)
    List<Object[]> countProductsByGroup(@Param("tenantId") UUID tenantId);

    @Query("""
            select count(p) from Product p join p.addonGroups l
            where p.tenantId = :tenantId and l.groupId = :groupId
            """)
    long countProducts(@Param("tenantId") UUID tenantId, @Param("groupId") UUID groupId);

    /** Opções de adicional pelos ids (insumos baixados na venda, D-126). */
    @Query("select a from Addon a where a.id in :ids")
    List<com.slsmart.catalog.domain.Addon> findAddons(@Param("ids") Collection<UUID> ids);
}
