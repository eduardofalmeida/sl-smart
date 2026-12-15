package com.slsmart.platform.service;

import com.slsmart.audit.dto.PlatformAuditEntry;
import com.slsmart.audit.service.AuditService;
import com.slsmart.billing.repository.SubscriptionRepository;
import com.slsmart.identity.domain.UserStatus;
import com.slsmart.identity.repository.AppUserRepository;
import com.slsmart.platform.dto.PlatformStoreSummary;
import com.slsmart.platform.dto.PlatformUsageResponse;
import com.slsmart.platform.dto.PlatformUserSummary;
import com.slsmart.shared.tenant.TenantContext;
import com.slsmart.shared.web.PageResponse;
import com.slsmart.tenant.dto.CompanyResponse;
import com.slsmart.tenant.dto.CompanyUpdateRequest;
import com.slsmart.tenant.repository.StoreRepository;
import com.slsmart.tenant.service.TenantService;
import java.util.List;
import java.util.Objects;
import java.util.UUID;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

/** Ficha da empresa para o administrador da plataforma. Sempre em modo sistema. */
@Service
public class PlatformDirectoryService {

    private final TenantService tenants;
    private final StoreRepository stores;
    private final AppUserRepository users;
    private final SubscriptionRepository subscriptions;
    private final AuditService audit;
    private final TransactionTemplate tx;

    public PlatformDirectoryService(TenantService tenants, StoreRepository stores, AppUserRepository users,
                                    SubscriptionRepository subscriptions, AuditService audit, TransactionTemplate tx) {
        this.tenants = tenants;
        this.stores = stores;
        this.users = users;
        this.subscriptions = subscriptions;
        this.audit = audit;
        this.tx = tx;
    }

    public CompanyResponse update(UUID tenantId, CompanyUpdateRequest request) {
        return TenantContext.callAsSystem(() -> tenants.updateForPlatform(tenantId, request));
    }

    public List<PlatformStoreSummary> stores(UUID tenantId) {
        return Objects.requireNonNull(TenantContext.callAsSystem(() -> tx.execute(status -> {
            tenants.get(tenantId);
            return stores.findAllByTenantId(tenantId, Sort.by("name")).stream()
                    .map(store -> new PlatformStoreSummary(store.getId(), store.getName(), store.getType(),
                            store.isActive(), store.getCreatedAt()))
                    .toList();
        })));
    }

    public List<PlatformUserSummary> users(UUID tenantId) {
        return Objects.requireNonNull(TenantContext.callAsSystem(() -> tx.execute(status -> {
            tenants.get(tenantId);
            return users.findByTenantIdOrderByFullNameAsc(tenantId).stream()
                    .map(user -> new PlatformUserSummary(user.getId(), user.getFullName(), user.getEmail(),
                            user.getStatus(), user.roleCodes().stream().sorted().toList(),
                            user.getCredentials().getLastLoginAt()))
                    .toList();
        })));
    }

    public PlatformUsageResponse usage(UUID tenantId) {
        return Objects.requireNonNull(TenantContext.callAsSystem(() -> tx.execute(status -> {
            tenants.get(tenantId);
            long activeStores = stores.countByTenantIdAndActiveTrue(tenantId);
            long activeUsers = users.countByTenantIdAndStatus(tenantId, UserStatus.ACTIVE);
            return subscriptions.findByTenantId(tenantId)
                    .map(subscription -> new PlatformUsageResponse(activeStores, subscription.getPlan().getMaxStores(),
                            activeUsers, subscription.getPlan().getMaxUsers(), subscription.getStatus()))
                    .orElseGet(() -> new PlatformUsageResponse(activeStores, null, activeUsers, null, null));
        })));
    }

    public PageResponse<PlatformAuditEntry> history(UUID tenantId, Pageable pageable) {
        return TenantContext.callAsSystem(() -> {
            tenants.get(tenantId);
            return audit.companyHistory(tenantId, pageable);
        });
    }
}
