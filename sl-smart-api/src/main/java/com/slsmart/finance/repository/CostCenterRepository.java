package com.slsmart.finance.repository;

import com.slsmart.finance.domain.CostCenter;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface CostCenterRepository extends JpaRepository<CostCenter, UUID> {

    Optional<CostCenter> findByIdAndTenantId(UUID id, UUID tenantId);

    Optional<CostCenter> findByTenantIdAndCode(UUID tenantId, String code);

    boolean existsByTenantIdAndCodeIgnoreCase(UUID tenantId, String code);

    boolean existsByTenantIdAndCodeIgnoreCaseAndIdNot(UUID tenantId, String code, UUID id);

    List<CostCenter> findByTenantIdOrderByNameAsc(UUID tenantId);

    long countByTenantId(UUID tenantId);
}
