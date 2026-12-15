package com.slsmart.billing.gateway;

import java.util.UUID;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

/**
 * Gera referência de cobrança local. Não marca como pago — a confirmação vem do webhook
 * ou do administrador ({@code paid=true}).
 */
@Component
@ConditionalOnProperty(name = "slsmart.billing.provider", havingValue = "stub")
public class StubBillingGateway implements BillingGateway {

    @Override
    public ChargeResult charge(ChargeRequest request) {
        String reference = request.reference() == null || request.reference().isBlank()
                ? "STUB-" + UUID.randomUUID().toString().replace("-", "").substring(0, 20)
                : request.reference();
        return new ChargeResult(false, reference, "Cobrança stub aguardando webhook ou confirmação manual.");
    }
}
