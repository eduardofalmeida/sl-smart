package com.slsmart.inventory.repository;

import com.slsmart.inventory.domain.PurchaseXmlImport;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface PurchaseXmlImportRepository extends JpaRepository<PurchaseXmlImport, UUID> {

    Optional<PurchaseXmlImport> findByTenantIdAndAccessKey(UUID tenantId, String accessKey);
}
