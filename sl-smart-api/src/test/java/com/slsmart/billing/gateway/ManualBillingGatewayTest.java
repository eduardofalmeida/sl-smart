package com.slsmart.billing.gateway;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class ManualBillingGatewayTest {

    @Test
    void recordsPendingChargeWithReference() {
        var gateway = new ManualBillingGateway();
        UUID subscriptionId = UUID.randomUUID();
        var result = gateway.charge(new ChargeRequest(UUID.randomUUID(), subscriptionId, new BigDecimal("99.00"), null));
        assertThat(result.paid()).isFalse();
        assertThat(result.reference()).isEqualTo("MANUAL-" + subscriptionId);

        var named = gateway.charge(new ChargeRequest(UUID.randomUUID(), subscriptionId, new BigDecimal("10.00"), "REC"));
        assertThat(named.reference()).isEqualTo("REC");
    }
}
