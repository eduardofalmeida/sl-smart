package com.slsmart.dining;

import static org.assertj.core.api.Assertions.assertThat;

import com.fasterxml.jackson.databind.JsonNode;
import com.slsmart.support.CatalogFixtures;
import com.slsmart.support.IntegrationTest;
import com.slsmart.support.TestApi;
import com.slsmart.support.TestApi.Response;
import com.slsmart.support.TestApi.TenantFixture;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpMethod;

/** Fase 12.6 (D-125): mesa com várias comandas independentes. */
@IntegrationTest
class TableMultipleTabsIntegrationTest {

    @Autowired
    private TestApi api;

    private String token;
    private UUID storeId;
    private UUID dishId;
    private UUID drinkId;
    private UUID cashId;

    @BeforeEach
    void setUp() {
        CatalogFixtures catalog = new CatalogFixtures(api);
        TenantFixture tenant = api.onboard("Mesa " + UUID.randomUUID().toString().substring(0, 6));
        token = tenant.ownerToken();
        storeId = tenant.storeId();
        UUID categoryId = catalog.category(token, "Cardápio", null);
        dishId = product(catalog, categoryId, "Picanha", "49.90");
        drinkId = product(catalog, categoryId, "Pilsen", "8.90");
        UUID registerId = api.post("/api/v1/cash/registers", token, Map.of("name", "Caixa salão"), storeId).id();
        api.post("/api/v1/cash/sessions", token, Map.of("registerId", registerId, "openingFund", "50.00"), storeId);
        for (JsonNode method : api.get("/api/v1/payment-methods", token, storeId).body()) {
            if ("CASH".equals(method.path("kind").asText())) {
                cashId = UUID.fromString(method.path("id").asText());
            }
        }
    }

    @Test
    void twoTabsOnOneTableCloseOneAloneThenCloseTheTableWithTheRest() {
        UUID tableId = table("Mesa 5");
        UUID joao = open(tableId, "João");
        UUID maria = open(tableId, "Maria");
        assertThat(joao).isNotEqualTo(maria);
        addItem(joao, dishId);
        addItem(maria, drinkId);

        JsonNode mapped = tableNode(tableId);
        assertThat(mapped.path("status").asText()).isEqualTo("OCCUPIED");
        assertThat(mapped.path("openTabCount").asInt()).isEqualTo(2);
        assertThat(mapped.path("openTotal").decimalValue()).isEqualByComparingTo("58.80");
        assertThat(mapped.path("openTabs").get(0).path("guestName").asText()).isEqualTo("João");

        // Maria paga sozinha: a mesa continua ocupada pela comanda do João.
        Response alone = api.post("/api/v1/tabs/" + maria + "/close", token, Map.of(
                "payments", List.of(Map.of("paymentMethodId", cashId, "amount", "8.90"))), storeId, "maria-close");
        assertThat(alone.status()).as(alone.body().toString()).isEqualTo(200);
        assertThat(alone.text("status")).isEqualTo("CLOSED");
        assertThat(tableNode(tableId).path("status").asText()).isEqualTo("OCCUPIED");
        assertThat(tableNode(tableId).path("openTabCount").asInt()).isEqualTo(1);

        // Pedro chega na mesa ocupada; um item do João vai para a comanda do Pedro.
        UUID pedro = open(tableId, "Pedro");
        addItem(joao, drinkId);
        UUID joaoDrink = itemId(joao, 1);
        Response moved = api.post("/api/v1/tabs/" + joao + "/items/move", token,
                Map.of("targetTabId", pedro, "itemIds", List.of(joaoDrink)), storeId);
        assertThat(moved.status()).as(moved.body().toString()).isEqualTo(200);
        assertThat(moved.body().path("items")).hasSize(1);
        assertThat(api.get("/api/v1/tabs/" + pedro, token, storeId).body().path("items")).hasSize(1);
        assertThat(api.post("/api/v1/tabs/" + joao + "/items/move", token,
                Map.of("targetTabId", joao, "itemIds", List.of(joaoDrink)), storeId).status()).isEqualTo(422);

        // Pré-conta da mesa: as duas comandas aguardam pagamento.
        Response check = api.post("/api/v1/dining-tables/" + tableId + "/check", token, null, storeId);
        assertThat(check.status()).as(check.body().toString()).isEqualTo(200);
        assertThat(check.body().path("tabs")).hasSize(2);
        assertThat(check.body().path("total").decimalValue()).isEqualByComparingTo("58.80");
        assertThat(check.text("status")).isEqualTo("AWAITING_PAYMENT");

        Response wrongSum = api.post("/api/v1/dining-tables/" + tableId + "/close", token, Map.of(
                "payments", List.of(Map.of("paymentMethodId", cashId, "amount", "50.00"))), storeId, "table-wrong");
        assertThat(wrongSum.status()).isEqualTo(422);

        // Um pagamento em dinheiro de R$ 100 para a mesa: uma venda por comanda, troco na última.
        Map<String, Object> pay = Map.of("payments", List.of(
                Map.of("paymentMethodId", cashId, "amount", "58.80", "receivedAmount", "100.00")));
        Response closed = api.post("/api/v1/dining-tables/" + tableId + "/close", token, pay, storeId, "table-close");
        assertThat(closed.status()).as(closed.body().toString()).isEqualTo(200);
        assertThat(closed.body().path("tabs")).hasSize(2);
        assertThat(closed.body().path("total").decimalValue()).isEqualByComparingTo("58.80");
        assertThat(closed.body().path("changeAmount").decimalValue()).isEqualByComparingTo("41.20");
        JsonNode first = closed.body().path("tabs").get(0);
        JsonNode second = closed.body().path("tabs").get(1);
        assertThat(first.path("id").asText()).isEqualTo(joao.toString());
        assertThat(first.path("sale").path("total").decimalValue()).isEqualByComparingTo("49.90");
        assertThat(second.path("sale").path("total").decimalValue()).isEqualByComparingTo("8.90");
        assertThat(second.path("sale").path("changeAmount").decimalValue()).isEqualByComparingTo("41.20");
        assertThat(first.path("sale").path("id").asText()).isNotEqualTo(second.path("sale").path("id").asText());
        assertThat(tableNode(tableId).path("status").asText()).isEqualTo("FREE");
        assertThat(tableNode(tableId).path("openTabCount").asInt()).isZero();

        Response replay = api.post("/api/v1/dining-tables/" + tableId + "/close", token, pay, storeId, "table-close");
        assertThat(replay.status()).isEqualTo(200);
        assertThat(replay.body().path("tabs").get(0).path("sale").path("id").asText())
                .isEqualTo(first.path("sale").path("id").asText());
        Response nothing = api.post("/api/v1/dining-tables/" + tableId + "/close", token, pay, storeId, "table-empty");
        assertThat(nothing.status()).isEqualTo(422);

        Response audit = api.get("/api/v1/audit-logs?action=DINING_TABLE_CLOSED", token);
        assertThat(audit.body().path("content")).hasSize(1);
    }

    @Test
    void simultaneousOpeningsOnTheSameTableBothSucceed() throws Exception {
        UUID tableId = table("Mesa 9");
        int attempts = 4;
        CountDownLatch start = new CountDownLatch(1);
        ExecutorService pool = Executors.newFixedThreadPool(attempts);
        try {
            List<Future<Response>> results = new ArrayList<>();
            for (int index = 0; index < attempts; index++) {
                String guest = "Cliente " + index;
                Callable<Response> call = () -> {
                    start.await();
                    return api.post("/api/v1/tabs", token,
                            Map.of("type", "TABLE", "tableId", tableId, "covers", 1, "guestName", guest), storeId);
                };
                results.add(pool.submit(call));
            }
            start.countDown();
            Set<String> numbers = new HashSet<>();
            for (Future<Response> result : results) {
                Response response = result.get();
                assertThat(response.status()).as(response.body().toString()).isEqualTo(201);
                numbers.add(response.text("number"));
            }
            assertThat(numbers).hasSize(attempts);
        } finally {
            pool.shutdownNow();
        }
        JsonNode mapped = tableNode(tableId);
        assertThat(mapped.path("status").asText()).isEqualTo("OCCUPIED");
        assertThat(mapped.path("openTabCount").asInt()).isEqualTo(attempts);
    }

    @Test
    void qrGuestsGetTheirOwnTabByNameAndThePublicPageHidesTheOthers() {
        Response created = api.post("/api/v1/dining-tables", token, Map.of("name", "Mesa QR", "seats", 4), storeId);
        UUID tableId = created.id();
        String path = "/api/v1/public/tables/" + created.text("qrToken") + "/orders";

        Response ana = guestOrder(path, "Ana", "qr-ana-1");
        assertThat(ana.status()).as(ana.body().toString()).isEqualTo(201);
        Response anaAgain = guestOrder(path, "  ana ", "qr-ana-2");
        assertThat(anaAgain.text("id")).isEqualTo(ana.text("id"));
        assertThat(anaAgain.body().path("items")).hasSize(2);
        Response bia = guestOrder(path, "Bia", "qr-bia-1");
        assertThat(bia.status()).as(bia.body().toString()).isEqualTo(201);
        assertThat(bia.text("id")).isNotEqualTo(ana.text("id"));
        Response nameless = guestOrder(path, " ", "qr-none-1");
        assertThat(nameless.status()).isEqualTo(422);

        assertThat(tableNode(tableId).path("openTabCount").asInt()).isEqualTo(2);
        Response page = api.get("/api/v1/public/tables/" + created.text("qrToken"), null);
        assertThat(page.body().has("openTabId")).isFalse();
        assertThat(page.body().toString()).doesNotContain("Ana").doesNotContain("Bia");

        // Separar mantém a comanda nova na mesma mesa.
        UUID anaTab = UUID.fromString(ana.text("id"));
        Response split = api.post("/api/v1/tabs/" + anaTab + "/split", token,
                Map.of("itemIds", List.of(itemId(anaTab, 1))), storeId);
        assertThat(split.status()).as(split.body().toString()).isEqualTo(200);
        assertThat(split.text("tableId")).isEqualTo(tableId.toString());
        assertThat(tableNode(tableId).path("openTabCount").asInt()).isEqualTo(3);
        Response tabs = api.get("/api/v1/dining-tables/" + tableId + "/tabs", token, storeId);
        assertThat(tabs.body().path("tabs")).hasSize(3);
        assertThat(tabs.body().path("total").decimalValue()).isEqualByComparingTo("26.70");
    }

    private Response guestOrder(String path, String name, String key) {
        return api.call(HttpMethod.POST, path, null, Map.of("guestName", name,
                "items", List.of(Map.of("variantId", drinkId, "quantity", "1"))), Map.of("Idempotency-Key", key));
    }

    private UUID table(String name) {
        return api.post("/api/v1/dining-tables", token, Map.of("name", name, "seats", 6), storeId).id();
    }

    private UUID open(UUID tableId, String guest) {
        Response opened = api.post("/api/v1/tabs", token,
                Map.of("type", "TABLE", "tableId", tableId, "covers", 1, "guestName", guest), storeId);
        assertThat(opened.status()).as(opened.body().toString()).isEqualTo(201);
        return opened.id();
    }

    private void addItem(UUID tabId, UUID variantId) {
        Response added = api.post("/api/v1/tabs/" + tabId + "/items", token,
                Map.of("variantId", variantId, "quantity", "1"), storeId);
        assertThat(added.status()).as(added.body().toString()).isEqualTo(200);
    }

    private UUID itemId(UUID tabId, int index) {
        return UUID.fromString(api.get("/api/v1/tabs/" + tabId, token, storeId).body()
                .path("items").get(index).path("id").asText());
    }

    private JsonNode tableNode(UUID tableId) {
        for (JsonNode node : api.get("/api/v1/dining-tables", token, storeId).body()) {
            if (tableId.toString().equals(node.path("id").asText())) {
                return node;
            }
        }
        throw new AssertionError("Mesa não encontrada");
    }

    private UUID product(CatalogFixtures catalog, UUID categoryId, String name, String price) {
        Map<String, Object> variant = CatalogFixtures.variant(null, null, price);
        variant.put("costPrice", "1.00");
        Map<String, Object> body = CatalogFixtures.productBody(categoryId, name, List.of(variant));
        body.put("sendToKitchen", false);
        body.put("trackStock", false);
        return UUID.fromString(catalog.product(token, body).body().path("variants").get(0).path("id").asText());
    }
}
