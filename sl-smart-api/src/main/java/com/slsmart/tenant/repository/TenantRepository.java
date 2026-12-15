package com.slsmart.tenant.repository;

import com.slsmart.tenant.domain.Tenant;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface TenantRepository extends JpaRepository<Tenant, UUID> {

    boolean existsByDocument(String document);

    @Query("""
            select t from Tenant t
            where :search is null
               or lower(t.tradeName) like :search
               or lower(t.legalName) like :search
               or t.document like :search
            """)
    Page<Tenant> search(@Param("search") String search, Pageable pageable);
}
