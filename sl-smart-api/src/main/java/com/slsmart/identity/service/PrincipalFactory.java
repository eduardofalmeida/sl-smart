package com.slsmart.identity.service;

import com.slsmart.identity.domain.AppUser;
import com.slsmart.identity.domain.PlatformAdmin;
import com.slsmart.shared.security.AuthenticatedPrincipal;
import com.slsmart.shared.security.PrincipalType;
import com.slsmart.shared.security.TokenClaims;
import com.slsmart.tenant.service.StoreService;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.springframework.stereotype.Component;

/**
 * Calcula as autorizações atuais de um usuário a partir do banco: papéis, permissões efetivas e lojas
 * acessíveis (todas as ativas para o proprietário; as atribuídas e ativas para os demais).
 */
@Component
public class PrincipalFactory {

    private final AccessCatalogService catalog;
    private final StoreService storeService;

    public PrincipalFactory(AccessCatalogService catalog, StoreService storeService) {
        this.catalog = catalog;
        this.storeService = storeService;
    }

    public AuthenticatedPrincipal forUser(AppUser user) {
        Set<String> roles = user.roleCodes();
        Set<String> permissions = catalog.effectivePermissions(roles, user.overrides());
        return new AuthenticatedPrincipal(user.getId(), PrincipalType.USER, user.getTenantId(), roles, permissions,
                accessibleStores(user), user.getCredentials().isMustChangePassword());
    }

    public AuthenticatedPrincipal forPlatformAdmin(PlatformAdmin admin) {
        return new AuthenticatedPrincipal(admin.getId(), PrincipalType.PLATFORM_ADMIN, null,
                Set.of(TokenClaims.PLATFORM_ADMIN_ROLE), Set.of(), Set.of(),
                admin.getCredentials().isMustChangePassword());
    }

    public Set<UUID> accessibleStores(AppUser user) {
        List<UUID> active = storeService.activeStoreIds(user.getTenantId());
        if (user.isOwner()) {
            return Set.copyOf(active);
        }
        Set<UUID> assigned = new HashSet<>(user.storeIds());
        assigned.retainAll(active);
        return assigned;
    }
}
