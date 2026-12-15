package com.slsmart.platform.service;

import com.slsmart.billing.service.SubscriptionService;
import com.slsmart.identity.service.UserService;
import com.slsmart.platform.dto.TenantOnboardingRequest;
import com.slsmart.platform.dto.TenantOnboardingResponse;
import com.slsmart.shared.tenant.TenantContext;
import com.slsmart.shared.web.PageResponse;
import com.slsmart.tenant.domain.Store;
import com.slsmart.tenant.domain.Tenant;
import com.slsmart.tenant.dto.CompanyResponse;
import com.slsmart.tenant.service.StoreService;
import com.slsmart.tenant.service.TenantService;
import java.util.UUID;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Administração de empresas pela plataforma. Opera fora de qualquer tenant (modo sistema), atribuindo
 * explicitamente o tenant a cada registro criado.
 */
@Service
public class PlatformTenantService {

    private final TenantService tenantService;
    private final StoreService storeService;
    private final UserService userService;
    private final SubscriptionService subscriptions;
    private final TransactionTemplate tx;

    public PlatformTenantService(TenantService tenantService, StoreService storeService, UserService userService,
                                 SubscriptionService subscriptions, TransactionTemplate tx) {
        this.tenantService = tenantService;
        this.storeService = storeService;
        this.userService = userService;
        this.subscriptions = subscriptions;
        this.tx = tx;
    }

    public TenantOnboardingResponse onboard(TenantOnboardingRequest request) {
        return TenantContext.callAsSystem(() -> tx.execute(status -> {
            Tenant tenant = tenantService.create(request.company());
            subscriptions.startTrial(tenant.getId());
            Store store = storeService.createForTenant(tenant.getId(), request.store());
            UUID ownerId = userService.createOwner(tenant.getId(), request.owner());
            return new TenantOnboardingResponse(tenantService.get(tenant.getId()), store.getId(), ownerId);
        }));
    }

    public PageResponse<CompanyResponse> search(String search, Pageable pageable) {
        return TenantContext.callAsSystem(() -> tenantService.search(search, pageable));
    }

    public CompanyResponse get(UUID tenantId) {
        return TenantContext.callAsSystem(() -> tenantService.get(tenantId));
    }
}
