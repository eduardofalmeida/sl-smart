package com.slsmart.offline.service;

import com.slsmart.catalog.service.StorePricingService;
import com.slsmart.offline.dto.OfflineSnapshot;
import com.slsmart.sales.service.PaymentMethodService;
import com.slsmart.shared.tenant.StoreContext;
import com.slsmart.shared.web.Pageables;
import java.time.Clock;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class OfflineCatalogService {

    private final StorePricingService pricing;
    private final PaymentMethodService paymentMethods;
    private final Clock clock;

    public OfflineCatalogService(StorePricingService pricing, PaymentMethodService paymentMethods, Clock clock) {
        this.pricing = pricing;
        this.paymentMethods = paymentMethods;
        this.clock = clock;
    }

    @Transactional
    public OfflineSnapshot snapshot() {
        var items = pricing.items(null, null, clock.instant(), PageRequest.of(0, Pageables.MAX_PAGE_SIZE));
        return new OfflineSnapshot(clock.instant(), StoreContext.requireStoreId(), items.content(),
                paymentMethods.list().stream().filter(com.slsmart.sales.dto.PaymentMethodResponse::active).toList());
    }
}
