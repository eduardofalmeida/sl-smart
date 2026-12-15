package com.slsmart.inventory.repository;

import com.slsmart.inventory.domain.Supplier;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface SupplierRepository extends JpaRepository<Supplier, UUID> {

    Optional<Supplier> findByIdAndTenantId(UUID id, UUID tenantId);

    boolean existsByTenantIdAndNameIgnoreCaseAndIdNot(UUID tenantId, String name, UUID id);

    boolean existsByTenantIdAndNameIgnoreCase(UUID tenantId, String name);

    boolean existsByTenantIdAndDocumentAndIdNot(UUID tenantId, String document, UUID id);

    boolean existsByTenantIdAndDocument(UUID tenantId, String document);

    Optional<Supplier> findByTenantIdAndDocument(UUID tenantId, String document);

    @Query("""
            select s from Supplier s
            where s.tenantId = :tenantId
              and (:active is null or s.active = :active)
              and (:search is null or lower(s.name) like :search or lower(coalesce(s.tradeName, '')) like :search
                   or (:digits is not null and s.document like concat('%', :digits, '%')))
            """)
    Page<Supplier> search(@Param("tenantId") UUID tenantId, @Param("search") String search,
                          @Param("digits") String digits, @Param("active") Boolean active, Pageable pageable);
}
