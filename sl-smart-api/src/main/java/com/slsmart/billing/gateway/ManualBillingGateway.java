package com.slsmart.billing.gateway;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

/** Registro manual: a cobrança só é considerada paga quando o administrador confirma. */
@Component
@ConditionalOnProperty(name = "slsmart.billing.provider", havingValue = "manual", matchIfMissing = true)
public class ManualBillingGateway implements BillingGateway {

    @Override
    public ChargeResult charge(ChargeRequest request) {
        String reference = request.reference() == null || request.reference().isBlank()
                ? "MANUAL-" + request.subscriptionId() : request.reference();
        return new ChargeResult(false, reference, "Cobrança registrada para confirmação manual.");
    }
}
