package com.slsmart.identity.service;

import com.slsmart.identity.domain.AppUser;
import com.slsmart.identity.domain.PlatformAdmin;
import com.slsmart.identity.repository.PlatformAdminRepository;
import com.slsmart.shared.exception.ErrorCode;
import com.slsmart.shared.security.AuthenticatedPrincipal;
import com.slsmart.shared.security.LiveAccess;
import com.slsmart.shared.tenant.StoreAccessVerifier;
import com.slsmart.shared.tenant.TenantContext;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.springframework.stereotype.Component;

@Component
public class LiveAccessGuard implements LiveAccess {

    private final AppUserAccessLoader users;
    private final PlatformAdminRepository admins;
    private final PrincipalFactory principals;
    private final StoreAccessVerifier stores;

    public LiveAccessGuard(AppUserAccessLoader users, PlatformAdminRepository admins, PrincipalFactory principals,
                           StoreAccessVerifier stores) {
        this.users = users;
        this.admins = admins;
        this.principals = principals;
        this.stores = stores;
    }

    @Override
    public Optional<ErrorCode> denial(AuthenticatedPrincipal principal, UUID storeId, String requestUri) {
        if (principal.isPlatformAdmin()) {
            if (storeId != null) {
                return Optional.of(ErrorCode.STORE_ACCESS_DENIED);
            }
            return TenantContext.callAsSystem(() -> adminDenial(principal, requestUri));
        }
        AppUser user = users.load(principal.subjectId());
        if (user == null || !user.isActive()) {
            return Optional.of(ErrorCode.SESSION_EXPIRED);
        }
        if (user.getCredentials().isMustChangePassword()) {
            if (!passwordChangeAllowed(requestUri)) {
                return Optional.of(ErrorCode.PASSWORD_CHANGE_REQUIRED);
            }
            return Optional.empty();
        }
        if (storeId != null) {
            Set<UUID> allowed = principals.accessibleStores(user);
            if (!allowed.contains(storeId) || !stores.isActiveStore(storeId)) {
                return Optional.of(ErrorCode.STORE_ACCESS_DENIED);
            }
        }
        return Optional.empty();
    }

    private Optional<ErrorCode> adminDenial(AuthenticatedPrincipal principal, String requestUri) {
        PlatformAdmin admin = admins.findById(principal.subjectId()).orElse(null);
        if (admin == null || !admin.isActive()) {
            return Optional.of(ErrorCode.SESSION_EXPIRED);
        }
        if (admin.getCredentials().isMustChangePassword()) {
            if (!passwordChangeAllowed(requestUri)) {
                return Optional.of(ErrorCode.PASSWORD_CHANGE_REQUIRED);
            }
            return Optional.empty();
        }
        return Optional.empty();
    }

    private static boolean passwordChangeAllowed(String requestUri) {
        return requestUri != null && (requestUri.equals("/api/v1/auth/me")
                || requestUri.equals("/api/v1/auth/change-password")
                || requestUri.equals("/api/v1/auth/logout"));
    }
}
