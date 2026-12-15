package com.slsmart.catalog.repository;

import com.slsmart.catalog.domain.StorePrice;
import java.util.Collection;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface StorePriceRepository extends JpaRepository<StorePrice, StorePrice.Key> {

    List<StorePrice> findAllByTenantIdAndStoreIdAndVariantIdIn(UUID tenantId, UUID storeId, Collection<UUID> variantIds);
}
