package com.slsmart.marketplace.repository;

import com.slsmart.marketplace.domain.MarketplaceOrder;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface MarketplaceOrderRepository extends JpaRepository<MarketplaceOrder, UUID> {

    Optional<MarketplaceOrder> findByTenantIdAndProviderAndExternalOrderId(UUID tenantId, String provider,
                                                                           String externalOrderId);
}
