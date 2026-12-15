package com.slsmart.whatsapp.service;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class WaMeWhatsAppGatewayTest {

    @Test
    void buildsWaMeLinkAndNeverMarksAsSent() {
        WaMeWhatsAppGateway gateway = new WaMeWhatsAppGateway();
        WhatsAppSendResult result = gateway.send("(11) 98888-7777", "Olá");
        assertThat(result.sent()).isFalse();
        assertThat(result.provider()).isEqualTo("NONE");
        assertThat(result.fallbackUrl()).isEqualTo(WaMeWhatsAppGateway.link("11988887777", "Olá"));
        assertThat(result.error()).contains("wa.me");
    }

    @Test
    void stripsNonDigitsFromDestination() {
        assertThat(WaMeWhatsAppGateway.link("+55 (11) 99999-0000", "oi"))
                .startsWith("https://wa.me/5511999990000?text=");
    }
}
