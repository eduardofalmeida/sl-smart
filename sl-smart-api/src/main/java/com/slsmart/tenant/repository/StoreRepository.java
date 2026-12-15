package com.slsmart.tenant.repository;

import com.slsmart.tenant.domain.Store;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/** Todas as consultas filtram explicitamente por tenant, além do filtro do Hibernate e do RLS. */
public interface StoreRepository extends JpaRepository<Store, UUID> {

    Optional<Store> findByIdAndTenantId(UUID id, UUID tenantId);

    List<Store> findAllByTenantId(UUID tenantId, Sort sort);

    List<Store> findAllByTenantIdAndIdIn(UUID tenantId, Collection<UUID> ids);

    boolean existsByIdAndTenantIdAndActiveTrue(UUID id, UUID tenantId);

    long countByTenantIdAndActiveTrue(UUID tenantId);

    @Query("select s.id from Store s where s.tenantId = :tenantId and s.active = true")
    List<UUID> findActiveIds(@Param("tenantId") UUID tenantId);

    boolean existsByTenantIdAndNameIgnoreCase(UUID tenantId, String name);

    boolean existsByTenantIdAndNameIgnoreCaseAndIdNot(UUID tenantId, String name, UUID id);

    @Query(value = "select app_store_slug_in_use(:slug, :ignoreId)", nativeQuery = true)
    boolean slugInUse(@Param("slug") String slug, @Param("ignoreId") UUID ignoreId);

    Optional<Store> findBySlugIgnoreCase(String slug);
}
