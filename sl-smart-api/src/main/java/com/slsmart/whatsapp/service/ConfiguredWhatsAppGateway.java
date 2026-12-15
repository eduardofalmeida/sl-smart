package com.slsmart.whatsapp.service;

import com.slsmart.whatsapp.domain.WhatsAppProvider;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

/** Tenta Meta, Evolution ou Z-API; qualquer falha vira fallback wa.me (RN-DLV-04). */
@Component
public class ConfiguredWhatsAppGateway {

    private static final Logger log = LoggerFactory.getLogger(ConfiguredWhatsAppGateway.class);

    private final RestClient http = RestClient.create();
    private final String metaToken;
    private final String metaPhoneId;
    private final String evolutionUrl;
    private final String evolutionKey;
    private final String zapiUrl;
    private final String zapiToken;

    public ConfiguredWhatsAppGateway(
            @Value("${slsmart.whatsapp.meta-token:}") String metaToken,
            @Value("${slsmart.whatsapp.meta-phone-id:}") String metaPhoneId,
            @Value("${slsmart.whatsapp.evolution-url:}") String evolutionUrl,
            @Value("${slsmart.whatsapp.evolution-key:}") String evolutionKey,
            @Value("${slsmart.whatsapp.zapi-url:}") String zapiUrl,
            @Value("${slsmart.whatsapp.zapi-token:}") String zapiToken) {
        this.metaToken = metaToken;
        this.metaPhoneId = metaPhoneId;
        this.evolutionUrl = evolutionUrl;
        this.evolutionKey = evolutionKey;
        this.zapiUrl = zapiUrl;
        this.zapiToken = zapiToken;
    }

    public boolean credentialsConfigured(WhatsAppProvider provider) {
        return switch (provider) {
            case META -> !metaToken.isBlank() && !metaPhoneId.isBlank();
            case EVOLUTION -> !evolutionUrl.isBlank() && !evolutionKey.isBlank();
            case ZAPI -> !zapiUrl.isBlank() && !zapiToken.isBlank();
            case NONE -> false;
        };
    }

    public WhatsAppSendResult send(WhatsAppProvider provider, String destination, String body) {
        try {
            return switch (provider) {
                case META -> sendMeta(destination, body);
                case EVOLUTION -> sendEvolution(destination, body);
                case ZAPI -> sendZapi(destination, body);
                case NONE -> WaMeWhatsAppGateway.link(destination, body) == null
                        ? new WhatsAppSendResult(false, "NONE", WaMeWhatsAppGateway.link(destination, body), null)
                        : new WhatsAppSendResult(false, "NONE", WaMeWhatsAppGateway.link(destination, body),
                                "Provedor não configurado");
            };
        } catch (RuntimeException ex) {
            log.warn("WhatsApp {} indisponível: {}", provider, ex.getMessage());
            return new WhatsAppSendResult(false, provider.name(), WaMeWhatsAppGateway.link(destination, body),
                    ex.getMessage());
        }
    }

    private WhatsAppSendResult sendMeta(String destination, String body) {
        if (metaToken.isBlank() || metaPhoneId.isBlank()) {
            return fallback(WhatsAppProvider.META, destination, body, "Credenciais Meta ausentes");
        }
        http.post()
                .uri("https://graph.facebook.com/v21.0/{id}/messages", metaPhoneId)
                .header("Authorization", "Bearer " + metaToken)
                .contentType(MediaType.APPLICATION_JSON)
                .body(Map.of(
                        "messaging_product", "whatsapp",
                        "to", destination.replaceAll("\\D", ""),
                        "type", "text",
                        "text", Map.of("body", body)))
                .retrieve()
                .toBodilessEntity();
        return new WhatsAppSendResult(true, "META", null, null);
    }

    private WhatsAppSendResult sendEvolution(String destination, String body) {
        if (evolutionUrl.isBlank() || evolutionKey.isBlank()) {
            return fallback(WhatsAppProvider.EVOLUTION, destination, body, "Credenciais Evolution ausentes");
        }
        http.post()
                .uri(evolutionUrl.replaceAll("/$", "") + "/message/sendText")
                .header("apikey", evolutionKey)
                .contentType(MediaType.APPLICATION_JSON)
                .body(Map.of("number", destination.replaceAll("\\D", ""), "text", body))
                .retrieve()
                .toBodilessEntity();
        return new WhatsAppSendResult(true, "EVOLUTION", null, null);
    }

    private WhatsAppSendResult sendZapi(String destination, String body) {
        if (zapiUrl.isBlank() || zapiToken.isBlank()) {
            return fallback(WhatsAppProvider.ZAPI, destination, body, "Credenciais Z-API ausentes");
        }
        http.post()
                .uri(zapiUrl.replaceAll("/$", "") + "/send-text")
                .header("Authorization", "Bearer " + zapiToken)
                .contentType(MediaType.APPLICATION_JSON)
                .body(Map.of("phone", destination.replaceAll("\\D", ""), "message", body))
                .retrieve()
                .toBodilessEntity();
        return new WhatsAppSendResult(true, "ZAPI", null, null);
    }

    private static WhatsAppSendResult fallback(WhatsAppProvider provider, String destination, String body,
                                               String error) {
        return new WhatsAppSendResult(false, provider.name(), WaMeWhatsAppGateway.link(destination, body), error);
    }
}
