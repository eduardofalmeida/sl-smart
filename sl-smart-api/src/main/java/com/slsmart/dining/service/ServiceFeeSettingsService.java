package com.slsmart.dining.service;

import com.slsmart.dining.dto.ServiceFeeSettingsRequest;
import com.slsmart.dining.dto.ServiceFeeSettingsResponse;
import com.slsmart.shared.audit.AuditActions;
import com.slsmart.shared.audit.AuditEvent;
import com.slsmart.shared.tenant.CrossTenantGuard;
import com.slsmart.shared.tenant.StoreContext;
import com.slsmart.shared.tenant.TenantContext;
import com.slsmart.tenant.domain.Store;
import com.slsmart.tenant.repository.StoreRepository;
import java.math.BigDecimal;
import java.util.Map;
import java.util.UUID;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Configuração da taxa de serviço da loja ativa (D-124). */
@Service
public class ServiceFeeSettingsService {

    private final StoreRepository stores;
    private final CrossTenantGuard crossTenantGuard;
    private final ApplicationEventPublisher events;

    public ServiceFeeSettingsService(StoreRepository stores, CrossTenantGuard crossTenantGuard,
                                     ApplicationEventPublisher events) {
        this.stores = stores;
        this.crossTenantGuard = crossTenantGuard;
        this.events = events;
    }

    @Transactional(readOnly = true)
    public ServiceFeeSettingsResponse get() {
        return toResponse(current());
    }

    @Transactional
    public ServiceFeeSettingsResponse update(ServiceFeeSettingsRequest request) {
        Store store = current();
        ServiceFeeSettingsResponse before = toResponse(store);
        store.configureServiceFee(request.enabled(), request.percent());
        ServiceFeeSettingsResponse after = toResponse(stores.saveAndFlush(store));
        events.publishEvent(AuditEvent.of(AuditActions.SERVICE_FEE_SETTINGS_UPDATED).entity("STORE", store.getId())
                .change(Map.of("enabled", before.enabled(), "percent", before.percent()),
                        Map.of("enabled", after.enabled(), "percent", after.percent()))
                .build());
        return after;
    }

    /** Percentual que uma comanda nova da loja grava; nulo quando a loja não cobra taxa. */
    @Transactional(readOnly = true)
    public BigDecimal percentForNewTab(UUID storeId) {
        return stores.findByIdAndTenantId(storeId, TenantContext.requireTenantId())
                .map(Store::serviceFeeForNewTab).orElse(null);
    }

    private Store current() {
        UUID storeId = StoreContext.requireStoreId();
        return stores.findByIdAndTenantId(storeId, TenantContext.requireTenantId())
                .orElseThrow(() -> crossTenantGuard.notFound("STORE", storeId, "Loja"));
    }

    private static ServiceFeeSettingsResponse toResponse(Store store) {
        return new ServiceFeeSettingsResponse(store.isServiceFeeEnabled(), store.getServiceFeePercent());
    }
}
