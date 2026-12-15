package com.slsmart.billing.gateway;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class StubBillingGatewayTest {

    @Test
    void generatesPendingReference() {
        StubBillingGateway gateway = new StubBillingGateway();
        ChargeResult result = gateway.charge(new ChargeRequest(UUID.randomUUID(), UUID.randomUUID(),
                new BigDecimal("99.00"), null));
        assertThat(result.paid()).isFalse();
        assertThat(result.reference()).startsWith("STUB-");
    }
}
