package com.slsmart.sales.payments;

import static org.assertj.core.api.Assertions.assertThat;

import com.slsmart.sales.domain.Payment;
import com.slsmart.sales.domain.PaymentKind;
import com.slsmart.sales.domain.PaymentMethod;
import com.slsmart.sales.domain.Sale;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class StubPaymentProviderTest {

    @Test
    void assignsExternalRefForPendingPix() {
        UUID tenantId = UUID.randomUUID();
        Sale sale = new Sale(tenantId, UUID.randomUUID(), UUID.randomUUID(), "V1", UUID.randomUUID(), null, null);
        PaymentMethod method = new PaymentMethod(tenantId, "PIX", PaymentKind.PIX, true, true, 1);
        Payment payment = sale.addPayment(method, new BigDecimal("10.00"), null);
        StubPaymentProvider provider = new StubPaymentProvider();

        var charge = provider.registerCharge(payment);

        assertThat(charge).isNotNull();
        assertThat(charge.provider()).isEqualTo("stub");
        assertThat(charge.externalRef()).startsWith("stub-");
        assertThat(payment.getExternalRef()).isEqualTo(charge.externalRef());
        assertThat(provider.registerCharge(payment).externalRef()).isEqualTo(charge.externalRef());
    }
}
