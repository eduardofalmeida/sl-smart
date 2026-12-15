package com.slsmart.whatsapp.service;

import static org.assertj.core.api.Assertions.assertThat;

import com.slsmart.whatsapp.domain.WhatsAppProvider;
import org.junit.jupiter.api.Test;

class ConfiguredWhatsAppGatewayTest {

    private final ConfiguredWhatsAppGateway gateway =
            new ConfiguredWhatsAppGateway("", "", "", "", "", "");

    @Test
    void fallsBackWhenMetaCredentialsMissing() {
        WhatsAppSendResult result = gateway.send(WhatsAppProvider.META, "11999990000", "Pedido pronto");
        assertThat(result.sent()).isFalse();
        assertThat(result.provider()).isEqualTo("META");
        assertThat(result.error()).containsIgnoringCase("credenciais");
        assertThat(result.fallbackUrl()).isEqualTo(WaMeWhatsAppGateway.link("11999990000", "Pedido pronto"));
    }

    @Test
    void fallsBackWhenEvolutionCredentialsMissing() {
        WhatsAppSendResult result = gateway.send(WhatsAppProvider.EVOLUTION, "11999990000", "x");
        assertThat(result.sent()).isFalse();
        assertThat(result.provider()).isEqualTo("EVOLUTION");
        assertThat(result.fallbackUrl()).startsWith("https://wa.me/");
    }

    @Test
    void fallsBackWhenZapiCredentialsMissing() {
        WhatsAppSendResult result = gateway.send(WhatsAppProvider.ZAPI, "11999990000", "x");
        assertThat(result.sent()).isFalse();
        assertThat(result.provider()).isEqualTo("ZAPI");
    }

    @Test
    void noneProviderUsesWaMe() {
        WhatsAppSendResult result = gateway.send(WhatsAppProvider.NONE, "5511988887777", "oi");
        assertThat(result.sent()).isFalse();
        assertThat(result.provider()).isEqualTo("NONE");
        assertThat(result.fallbackUrl()).startsWith("https://wa.me/5511988887777");
    }
}
