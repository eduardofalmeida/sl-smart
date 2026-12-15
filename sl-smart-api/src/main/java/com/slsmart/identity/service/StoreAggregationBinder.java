package com.slsmart.identity.service;

import com.slsmart.identity.domain.AppUser;
import com.slsmart.shared.security.AuthenticatedPrincipal;
import com.slsmart.shared.security.CurrentPrincipal;
import com.slsmart.shared.tenant.StoreAggregationScope;
import com.slsmart.shared.tenant.StoreScopeContext;
import com.slsmart.tenant.service.StoreService;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionSynchronizationManager;

@Service
public class StoreAggregationBinder implements StoreAggregationScope {

    private final AppUserAccessLoader users;
    private final StoreService stores;
    private final PrincipalFactory principals;
    private final JdbcTemplate jdbc;

    public StoreAggregationBinder(AppUserAccessLoader users, StoreService stores, PrincipalFactory principals,
                                  JdbcTemplate jdbc) {
        this.users = users;
        this.stores = stores;
        this.principals = principals;
        this.jdbc = jdbc;
    }

    @Override
    public void bind(boolean allStores) {
        String scope = "";
        if (allStores) {
            AuthenticatedPrincipal principal = CurrentPrincipal.require();
            if (principal.tenantId() == null || principal.isPlatformAdmin()) {
                scope = "none";
            } else {
                AppUser user = users.load(principal.subjectId());
                List<UUID> active = user == null ? List.of() : stores.activeStoreIds(user.getTenantId());
                Set<UUID> allowed = user == null ? Set.of() : principals.accessibleStores(user);
                if (user == null || !user.isActive() || allowed.isEmpty()) {
                    scope = "none";
                } else if (allowed.containsAll(active)) {
                    scope = "*";
                } else {
                    scope = allowed.stream().map(UUID::toString).sorted().collect(Collectors.joining(","));
                }
            }
        }
        StoreScopeContext.set(scope);
        if (TransactionSynchronizationManager.isActualTransactionActive()) {
            jdbc.queryForObject("select set_config('app.store_scope', ?, false)", String.class, scope);
        }
    }
}
