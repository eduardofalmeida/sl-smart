package com.slsmart.tenant.service;

import com.slsmart.shared.exception.ApiException;
import com.slsmart.shared.exception.ErrorCode;
import com.slsmart.shared.security.SecretMatch;
import com.slsmart.shared.tenant.TenantContext;
import com.slsmart.tenant.domain.Tenant;
import com.slsmart.tenant.repository.TenantRepository;
import java.util.UUID;
import org.springframework.stereotype.Service;

/** Confere o segredo do webhook da empresa. A resposta é a mesma para empresa desconhecida e segredo errado. */
@Service
public class WebhookAuthenticator {

    public enum Kind {
        PAYMENT, BILLING, MARKETPLACE
    }

    private final TenantRepository tenants;

    public WebhookAuthenticator(TenantRepository tenants) {
        this.tenants = tenants;
    }

    public void require(UUID tenantId, String provided, Kind kind) {
        String expected = tenantId == null ? null : TenantContext.callAsSystem(() -> tenants.findById(tenantId)
                .map(tenant -> secret(tenant, kind))
                .orElse(null));
        if (!SecretMatch.matches(expected, provided)) {
            throw new ApiException(ErrorCode.UNAUTHORIZED, "Webhook recusado.");
        }
    }

    private static String secret(Tenant tenant, Kind kind) {
        return switch (kind) {
            case PAYMENT -> tenant.getPaymentWebhookSecret();
            case BILLING -> tenant.getBillingWebhookSecret();
            case MARKETPLACE -> tenant.getMarketplaceWebhookSecret();
        };
    }
}
