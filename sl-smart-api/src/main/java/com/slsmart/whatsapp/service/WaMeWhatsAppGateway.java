package com.slsmart.whatsapp.service;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import org.springframework.stereotype.Component;

@Component
public class WaMeWhatsAppGateway implements WhatsAppGateway {

    @Override
    public WhatsAppSendResult send(String destination, String body) {
        return new WhatsAppSendResult(false, "NONE", link(destination, body), "Usando fallback wa.me");
    }

    static String link(String destination, String body) {
        String digits = destination == null ? "" : destination.replaceAll("\\D", "");
        String text = URLEncoder.encode(body == null ? "" : body, StandardCharsets.UTF_8);
        return "https://wa.me/" + digits + "?text=" + text;
    }
}
