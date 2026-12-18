package com.slsmart.experience;

import static org.assertj.core.api.Assertions.assertThat;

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
class ExperienceOfflineIntegrationTest {

    @Autowired
    private TestApi api;

    private CatalogFixtures catalog;
    private String token;
    private UUID storeId;
    private UUID categoryId;
    private UUID dishId;
    private UUID drinkId;

    @BeforeEach
    void setUp() {
        catalog = new CatalogFixtures(api);
        TenantFixture tenant = api.onboard("Exp " + UUID.randomUUID().toString().substring(0, 6));
        token = tenant.ownerToken();
        storeId = tenant.storeId();
        categoryId = catalog.category(token, "Cardápio", null);
        dishId = product("Picanha " + UUID.randomUUID().toString().substring(0, 4), "49.90", true, true);
        drinkId = product("Pilsen " + UUID.randomUUID().toString().substring(0, 4), "8.90", false, true);
        api.post("/api/v1/stock/movements", token, Map.of(
                "variantId", dishId, "reason", "PURCHASE", "quantity", "5", "unitCost", "20.00"), storeId);
        api.post("/api/v1/stock/movements", token, Map.of(
                "variantId", drinkId, "reason", "PURCHASE", "quantity", "5", "unitCost", "3.00"), storeId);
    }

    @Test
    void publicQrOrderOfflineCashSaleAndAssistant() {
        Response table = api.post("/api/v1/dining-tables", token, Map.of("name", "Mesa QR", "seats", 4), storeId);
        assertThat(table.status()).as(table.body().toString()).isEqualTo(201);
        String qrToken = table.body().path("qrToken").asText();
        assertThat(qrToken).isNotBlank().hasSize(16);

        Response publicTable = api.get("/api/v1/public/tables/" + qrToken, null);
        assertThat(publicTable.status()).as(publicTable.body().toString()).isEqualTo(200);
        assertThat(publicTable.text("tableName")).isEqualTo("Mesa QR");
        assertThat(publicTable.body().path("menu").isArray()).isTrue();

        Response missing = api.get("/api/v1/public/tables/missingtokenxxxx", null);
        assertThat(missing.status()).isEqualTo(404);

        Map<String, Object> order = Map.of(
                "guestName", "Ana",
                "items", List.of(Map.of("variantId", dishId, "quantity", "1")));
        String orderPath = "/api/v1/public/tables/" + qrToken + "/orders";
        Response withoutKey = api.post(orderPath, null, order);
        assertThat(withoutKey.status()).isEqualTo(400);
        assertThat(withoutKey.code()).isEqualTo("VALIDATION_ERROR");

        Map<String, String> keyed = Map.of("Idempotency-Key", "qr-order-" + qrToken);
        Response ordered = api.call(HttpMethod.POST, orderPath, null, order, keyed);
        assertThat(ordered.status()).as(ordered.body().toString()).isEqualTo(201);
        assertThat(ordered.text("status")).isEqualTo("OPEN");
        assertThat(ordered.body().path("items")).hasSize(1);

        Response orderReplay = api.call(HttpMethod.POST, orderPath, null, order, keyed);
        assertThat(orderReplay.status()).as(orderReplay.body().toString()).isEqualTo(201);
        assertThat(orderReplay.text("id")).isEqualTo(ordered.text("id"));
        assertThat(orderReplay.body().path("items")).hasSize(1);

        Response snapshot = api.get("/api/v1/offline/snapshot", token, storeId);
        assertThat(snapshot.status()).as(snapshot.body().toString()).isEqualTo(200);
        assertThat(snapshot.body().path("items").isArray()).isTrue();
        assertThat(snapshot.body().path("paymentMethods").isArray()).isTrue();

        UUID registerId = api.post("/api/v1/cash/registers", token, Map.of("name", "Caixa offline"), storeId).id();
        api.post("/api/v1/cash/sessions", token, Map.of("registerId", registerId, "openingFund", "80.00"), storeId);
        Response methods = api.get("/api/v1/payment-methods", token, storeId);
        UUID cashId = methodId(methods, "CASH");
        UUID pixId = methodId(methods, "PIX");

        Response pixOffline = api.post("/api/v1/offline/sales", token, Map.of(
                "items", List.of(Map.of("variantId", drinkId, "quantity", "1")),
                "payments", List.of(Map.of("paymentMethodId", pixId, "amount", "8.90", "receivedAmount", "8.90"))),
                storeId, "off-pix-01");
        assertThat(pixOffline.code()).isEqualTo("BUSINESS_RULE_VIOLATION");

        Response emptyPay = api.post("/api/v1/offline/sales", token, Map.of(
                "items", List.of(Map.of("variantId", drinkId, "quantity", "1")),
                "payments", List.of()), storeId, "off-empty-01");
        assertThat(emptyPay.code()).isEqualTo("BUSINESS_RULE_VIOLATION");

        Response offlineSale = api.post("/api/v1/offline/sales", token, Map.of(
                "items", List.of(Map.of("variantId", drinkId, "quantity", "1")),
                "payments", List.of(Map.of("paymentMethodId", cashId, "amount", "8.90", "receivedAmount", "10.00"))),
                storeId, "off-cash-01");
        assertThat(offlineSale.status()).as(offlineSale.body().toString()).isEqualTo(201);
        assertThat(offlineSale.text("status")).isEqualTo("COMPLETED");

        Response replay = api.post("/api/v1/offline/sales", token, Map.of(
                "items", List.of(Map.of("variantId", drinkId, "quantity", "1")),
                "payments", List.of(Map.of("paymentMethodId", cashId, "amount", "8.90", "receivedAmount", "10.00"))),
                storeId, "off-cash-01");
        assertThat(replay.id()).isEqualTo(offlineSale.id());

        Response replenish = api.get("/api/v1/insights/replenishment", token, storeId);
        assertThat(replenish.status()).isEqualTo(200);
        assertThat(replenish.body().isArray()).isTrue();

        Response upsell = api.get("/api/v1/insights/upsell?variantId=" + drinkId, token, storeId);
        assertThat(upsell.status()).isEqualTo(200);

        Response queries = api.get("/api/v1/assistant/queries", token, storeId);
        assertThat(queries.status()).isEqualTo(200);
        assertThat(queries.body()).hasSize(7);
        assertThat(queries.body().findValuesAsText("key")).contains("MARGIN_ABC");

        Response asked = api.post("/api/v1/assistant/ask", token, Map.of("key", "SALES_TODAY"), storeId);
        assertThat(asked.status()).as(asked.body().toString()).isEqualTo(200);
        assertThat(asked.text("key")).isEqualTo("SALES_TODAY");
        assertThat(asked.body().path("data").path("count").asLong()).isGreaterThanOrEqualTo(1);

        Response unknown = api.post("/api/v1/assistant/ask", token, Map.of("key", "HACK"), storeId);
        assertThat(unknown.code()).isEqualTo("BUSINESS_RULE_VIOLATION");
    }

    private UUID product(String name, String price, boolean kitchen, boolean stock) {
        Map<String, Object> variant = CatalogFixtures.variant(null, null, price);
        variant.put("costPrice", "1.00");
        Map<String, Object> body = CatalogFixtures.productBody(categoryId, name, List.of(variant));
        body.put("sendToKitchen", kitchen);
        body.put("trackStock", stock);
        Response created = catalog.product(token, body);
        return UUID.fromString(created.body().path("variants").get(0).path("id").asText());
    }

    private UUID methodId(Response methods, String kind) {
        for (var node : methods.body()) {
            if (kind.equals(node.path("kind").asText())) {
                return UUID.fromString(node.path("id").asText());
            }
        }
        throw new AssertionError("Forma " + kind + " não encontrada");
    }
}
