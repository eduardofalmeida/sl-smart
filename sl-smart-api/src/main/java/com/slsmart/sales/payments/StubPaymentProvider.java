package com.slsmart.sales.payments;

import com.slsmart.sales.domain.Payment;
import com.slsmart.sales.domain.PaymentStatus;
import java.util.UUID;
import org.springframework.stereotype.Component;

/** Gera chargeRef local para PIX pendente. Nunca marca como pago — isso vem do webhook ou do operador. */
@Component
public class StubPaymentProvider implements PaymentProvider {

    public static final String NAME = "stub";

    @Override
    public String name() {
        return NAME;
    }

    @Override
    public ChargeRef registerCharge(Payment payment) {
        if (payment.getStatus() != PaymentStatus.PENDING) {
            return null;
        }
        if (payment.getExternalRef() != null) {
            return new ChargeRef(NAME, payment.getExternalRef());
        }
        String ref = "stub-" + UUID.randomUUID().toString().replace("-", "").substring(0, 24);
        payment.assignExternalRef(NAME, ref);
        return new ChargeRef(NAME, ref);
    }
}
