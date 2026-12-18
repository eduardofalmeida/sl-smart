package com.slsmart.inventory.service;

import com.slsmart.inventory.dto.StockSettingsRequest;
import com.slsmart.inventory.dto.StockSettingsResponse;
import com.slsmart.shared.audit.AuditActions;
import com.slsmart.shared.audit.AuditEvent;
import com.slsmart.shared.tenant.CrossTenantGuard;
import com.slsmart.shared.tenant.StoreContext;
import com.slsmart.shared.tenant.TenantContext;
import com.slsmart.tenant.domain.StockShortagePolicy;
import com.slsmart.tenant.domain.Store;
import com.slsmart.tenant.repository.StoreRepository;
import java.util.Map;
import java.util.UUID;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Configuração de estoque da loja ativa: o que fazer quando falta insumo na venda (D-126). */
@Service
public class StockSettingsService {

    private final StoreRepository stores;
    private final CrossTenantGuard crossTenantGuard;
    private final ApplicationEventPublisher events;

    public StockSettingsService(StoreRepository stores, CrossTenantGuard crossTenantGuard,
                                ApplicationEventPublisher events) {
        this.stores = stores;
        this.crossTenantGuard = crossTenantGuard;
        this.events = events;
    }

    @Transactional(readOnly = true)
    public StockSettingsResponse get() {
        return new StockSettingsResponse(current().getStockShortagePolicy());
    }

    @Transactional
    public StockSettingsResponse update(StockSettingsRequest request) {
        Store store = current();
        StockShortagePolicy before = store.getStockShortagePolicy();
        store.configureStockShortage(request.shortagePolicy());
        stores.saveAndFlush(store);
        events.publishEvent(AuditEvent.of(AuditActions.STOCK_SETTINGS_UPDATED).entity("STORE", store.getId())
                .change(Map.of("shortagePolicy", before), Map.of("shortagePolicy", store.getStockShortagePolicy()))
                .build());
        return new StockSettingsResponse(store.getStockShortagePolicy());
    }

    /** Regra da loja; sem loja encontrada, o padrão (avisar e permitir). */
    @Transactional(readOnly = true)
    public StockShortagePolicy policy(UUID storeId) {
        return stores.findByIdAndTenantId(storeId, TenantContext.requireTenantId())
                .map(Store::getStockShortagePolicy).orElse(StockShortagePolicy.WARN);
    }

    private Store current() {
        UUID storeId = StoreContext.requireStoreId();
        return stores.findByIdAndTenantId(storeId, TenantContext.requireTenantId())
                .orElseThrow(() -> crossTenantGuard.notFound("STORE", storeId, "Loja"));
    }
}
