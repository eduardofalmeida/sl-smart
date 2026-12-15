package com.slsmart.catalog.repository;

import com.slsmart.catalog.domain.PriceRule;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface PriceRuleRepository extends JpaRepository<PriceRule, UUID>, JpaSpecificationExecutor<PriceRule> {

    Optional<PriceRule> findByIdAndTenantId(UUID id, UUID tenantId);

    /** Promoções ativas que valem para a loja (lojas explícitas ou todas as lojas). */
    @Query("""
            select distinct r from PriceRule r left join r.stores s
            where r.tenantId = :tenantId and r.active = true and (s.storeId = :storeId or r.stores is empty)
            """)
    List<PriceRule> findActiveForStore(@Param("tenantId") UUID tenantId, @Param("storeId") UUID storeId);
}
