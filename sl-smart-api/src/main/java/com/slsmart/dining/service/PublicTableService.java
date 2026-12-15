package com.slsmart.dining.service;

import com.slsmart.catalog.service.StorePricingService;
import com.slsmart.dining.domain.DiningTable;
import com.slsmart.dining.domain.Tab;
import com.slsmart.dining.dto.PublicTableOrderRequest;
import com.slsmart.dining.dto.PublicTableResponse;
import com.slsmart.dining.dto.TabResponse;
import com.slsmart.dining.repository.DiningTableRepository;
import com.slsmart.dining.repository.TabRepository;
import com.slsmart.sales.service.IdempotencyService;
import com.slsmart.shared.exception.ResourceNotFoundException;
import com.slsmart.shared.tenant.StoreContext;
import com.slsmart.shared.tenant.TenantContext;
import com.slsmart.shared.web.Pageables;
import com.slsmart.tenant.domain.Store;
import com.slsmart.tenant.repository.StoreRepository;
import java.time.Clock;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;

@Service
public class PublicTableService {

    private static final java.util.List<com.slsmart.dining.domain.TabStatus> OPEN = java.util.List.of(
            com.slsmart.dining.domain.TabStatus.OPEN, com.slsmart.dining.domain.TabStatus.AWAITING_PAYMENT);

    private final DiningTableRepository tables;
    private final TabRepository tabs;
    private final StoreRepository stores;
    private final StorePricingService pricing;
    private final TabService tabService;
    private final IdempotencyService idempotency;
    private final Clock clock;

    public PublicTableService(DiningTableRepository tables, TabRepository tabs, StoreRepository stores,
                              StorePricingService pricing, TabService tabService, IdempotencyService idempotency,
                              Clock clock) {
        this.tables = tables;
        this.tabs = tabs;
        this.stores = stores;
        this.pricing = pricing;
        this.tabService = tabService;
        this.idempotency = idempotency;
        this.clock = clock;
    }

    public PublicTableResponse get(String token) {
        return inTable(token, (table, store) -> {
            Tab open = tabs.findByDiningTableIdAndStatusIn(table.getId(), OPEN).orElse(null);
            var menu = pricing.items(null, null, clock.instant(), PageRequest.of(0, Pageables.MAX_PAGE_SIZE));
            return new PublicTableResponse(table.getId(), table.getName(), table.getQrToken(), store.getSlug(),
                    store.getName(), open == null ? null : open.getId(), open == null ? null : open.getNumber(),
                    menu.content());
        });
    }

    public TabResponse order(String token, PublicTableOrderRequest request, String idempotencyKey) {
        return inTable(token, (table, store) -> idempotency.run(idempotencyKey, request, TabResponse.class, "POST",
                "/api/v1/public/tables/" + token + "/orders", () -> tabService.placeGuestOrder(table, request)));
    }

    private <T> T inTable(String token, TableAction<T> action) {
        DiningTable table = TenantContext.callAsSystem(() -> tables.findByQrToken(token)
                .filter(DiningTable::isActive)
                .orElseThrow(() -> new ResourceNotFoundException("Mesa")));
        Store store = TenantContext.callAsSystem(() -> stores.findById(table.getStoreId())
                .filter(Store::isActive)
                .orElseThrow(() -> new ResourceNotFoundException("Loja")));
        StoreContext.set(store.getId());
        try {
            return TenantContext.callInTenant(store.getTenantId(), () -> action.apply(table, store));
        } finally {
            StoreContext.clear();
        }
    }

    @FunctionalInterface
    private interface TableAction<T> {
        T apply(DiningTable table, Store store);
    }
}
