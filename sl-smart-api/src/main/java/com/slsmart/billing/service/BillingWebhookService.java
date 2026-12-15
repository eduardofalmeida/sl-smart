package com.slsmart.billing.service;

import com.slsmart.billing.dto.SubscriptionPaymentResponse;
import com.slsmart.shared.exception.BusinessRuleException;
import com.slsmart.shared.validation.Normalizers;
import com.slsmart.tenant.service.WebhookAuthenticator;
import com.slsmart.tenant.service.WebhookAuthenticator.Kind;
import java.util.UUID;
import org.springframework.stereotype.Service;

@Service
public class BillingWebhookService {

    private final SubscriptionService subscriptions;
    private final WebhookAuthenticator authenticator;

    public BillingWebhookService(SubscriptionService subscriptions, WebhookAuthenticator authenticator) {
        this.subscriptions = subscriptions;
        this.authenticator = authenticator;
    }

    public SubscriptionPaymentResponse confirmStub(UUID tenantId, String secret, String reference) {
        authenticator.require(tenantId, secret, Kind.BILLING);
        String ref = Normalizers.text(reference);
        if (ref == null) {
            throw new BusinessRuleException("Informe a referência da cobrança.");
        }
        return subscriptions.confirmByReference(tenantId, ref);
    }
}
