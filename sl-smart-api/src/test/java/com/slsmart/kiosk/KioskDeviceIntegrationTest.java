package com.slsmart.kiosk;

import static org.assertj.core.api.Assertions.assertThat;

import com.fasterxml.jackson.databind.JsonNode;
import com.slsmart.support.CatalogFixtures;
import com.slsmart.support.IntegrationTest;
import com.slsmart.support.TestApi;
import com.slsmart.support.TestApi.Response;
import com.slsmart.support.TestApi.TenantFixture;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpMethod;

@IntegrationTest
class KioskDeviceIntegrationTest {

    @Autowired
    private TestApi api;

    private String token;
    private UUID storeId;
    private UUID burgerId;

    @BeforeEach
    void setUp() {
        CatalogFixtures catalog = new CatalogFixtures(api);
        TenantFixture tenant = api.onboard("Lanchonete Totem " + UUID.randomUUID().toString().substring(0, 6));
        token = tenant.ownerToken();
        storeId = tenant.storeId();
        UUID categoryId = catalog.category(token, "Lanches", null);
        Map<String, Object> variant = CatalogFixtures.variant(null, null, "32.00");
        Map<String, Object> body = CatalogFixtures.productBody(categoryId, "X-Burger", List.of(variant));
        body.put("sendToKitchen", true);
        Response created = catalog.product(token, body);
        burgerId = UUID.fromString(created.body().path("variants").get(0).path("id").asText());
    }

    @Test
    void deviceLinkOrdersToKitchenPaysAtCashierAndStopsWhenRevoked() {
        Response device = api.post("/api/v1/kiosk/devices", token, Map.of("name", "Totem da entrada"), storeId);
        assertThat(device.status()).as(device.body().toString()).isEqualTo(201);
        String link = device.text("token");
        assertThat(link).hasSizeGreaterThanOrEqualTo(40);
        Response listed = api.get("/api/v1/kiosk/devices", token, storeId);
        assertThat(listed.body()).hasSize(1);
        assertThat(listed.body().get(0).has("token")).as("o token só aparece na criação").isFalse();

        Response menu = api.get("/api/v1/public/kiosk/" + link, null);
        assertThat(menu.status()).as(menu.body().toString()).isEqualTo(200);
        assertThat(menu.text("deviceName")).isEqualTo("Totem da entrada");
        assertThat(menu.body().path("items").toString()).contains("X-Burger");

        Response nameless = order(link, " ", "kiosk-none");
        assertThat(nameless.status()).isEqualTo(422);
        Response placed = order(link, "Joana", "kiosk-joana-1");
        assertThat(placed.status()).as(placed.body().toString()).isEqualTo(201);
        assertThat(placed.text("guestName")).isEqualTo("Joana");
        assertThat(placed.body().path("total").decimalValue()).isEqualByComparingTo("64.00");
        assertThat(placed.body().has("id")).isFalse();
        Response replay = order(link, "Joana", "kiosk-joana-1");
        assertThat(replay.text("number")).isEqualTo(placed.text("number"));

        Response tabs = api.get("/api/v1/tabs", token, storeId);
        JsonNode kioskTab = null;
        for (JsonNode tab : tabs.body().path("content")) {
            if ("KIOSK".equals(tab.path("type").asText())) {
                assertThat(kioskTab).as("o replay não abre outra comanda").isNull();
                kioskTab = tab;
            }
        }
        assertThat(kioskTab).as(tabs.body().toString()).isNotNull();
        assertThat(kioskTab.path("number").asText()).isEqualTo(placed.text("number"));
        assertThat(kioskTab.path("notes").asText()).isEqualTo("Totem: Totem da entrada");
        assertThat(kioskTab.path("serviceFeeAmount").decimalValue()).isZero();
        Response tickets = api.get("/api/v1/kitchen/tickets", token, storeId);
        assertThat(tickets.body()).hasSize(1);
        assertThat(tickets.body().get(0).path("items").get(0).path("quantity").decimalValue()).isEqualByComparingTo("2");

        UUID registerId = api.post("/api/v1/cash/registers", token, Map.of("name", "Caixa"), storeId).id();
        api.post("/api/v1/cash/sessions", token, Map.of("registerId", registerId, "openingFund", "0.00"), storeId);
        UUID pixId = null;
        for (JsonNode method : api.get("/api/v1/payment-methods", token, storeId).body()) {
            if ("PIX".equals(method.path("kind").asText())) {
                pixId = UUID.fromString(method.path("id").asText());
            }
        }
        Response paid = api.post("/api/v1/tabs/" + kioskTab.path("id").asText() + "/close", token, Map.of(
                "payments", List.of(Map.of("paymentMethodId", pixId, "amount", "64.00"))), storeId, "kiosk-pay-1");
        assertThat(paid.status()).as(paid.body().toString()).isEqualTo(200);
        assertThat(paid.text("status")).isEqualTo("CLOSED");

        Response manual = api.post("/api/v1/tabs", token, Map.of("type", "KIOSK", "guestName", "X"), storeId);
        assertThat(manual.status()).isEqualTo(422);

        Response revoked = api.post("/api/v1/kiosk/devices/" + device.id() + "/revoke", token, Map.of(), storeId);
        assertThat(revoked.status()).isEqualTo(200);
        assertThat(revoked.body().path("active").asBoolean()).isFalse();
        assertThat(api.get("/api/v1/public/kiosk/" + link, null).status()).isEqualTo(404);
        assertThat(order(link, "Joana", "kiosk-joana-2").status()).isEqualTo(404);
        assertThat(api.get("/api/v1/public/kiosk/" + "x".repeat(43), null).status()).isEqualTo(404);
    }

    @Test
    void devicesAreScopedToTheStoreAndNeedSettingsPermission() {
        Response device = api.post("/api/v1/kiosk/devices", token, Map.of("name", "Balcão"), storeId);
        TenantFixture other = api.onboard("Outra " + UUID.randomUUID().toString().substring(0, 6));
        assertThat(api.get("/api/v1/kiosk/devices", other.ownerToken(), other.storeId()).body()).isEmpty();
        assertThat(api.post("/api/v1/kiosk/devices/" + device.id() + "/revoke", other.ownerToken(), Map.of(),
                other.storeId()).status()).isEqualTo(404);

        String email = TestApi.uniqueEmail("caixa");
        api.createUser(token, email, List.of("CASHIER"), List.of(storeId));
        String cashier = api.activate(email).token();
        assertThat(api.post("/api/v1/kiosk/devices", cashier, Map.of("name", "X"), storeId).status()).isEqualTo(403);
        Response blank = api.post("/api/v1/kiosk/devices", token, Map.of("name", " "), storeId);
        assertThat(blank.status()).isIn(400, 422);
    }

    private Response order(String link, String name, String key) {
        return api.call(HttpMethod.POST, "/api/v1/public/kiosk/" + link + "/orders", null, Map.of("guestName", name,
                "items", List.of(Map.of("variantId", burgerId, "quantity", "2"))), Map.of("Idempotency-Key", key));
    }
}
