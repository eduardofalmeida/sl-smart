package com.slsmart.dining;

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

@IntegrationTest
class DiningKitchenIntegrationTest {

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
        TenantFixture tenant = api.onboard("Rest " + UUID.randomUUID().toString().substring(0, 6));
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
    void openTableLaunchSendOnlyDishMarkReadyAndClose() {
        Response table = api.post("/api/v1/dining-tables", token, Map.of("name", "Mesa 1", "seats", 4), storeId);
        assertThat(table.status()).as(table.body().toString()).isEqualTo(201);
        UUID tableId = table.id();

        Response opened = api.post("/api/v1/tabs", token, Map.of("type", "TABLE", "tableId", tableId, "covers", 2),
                storeId);
        assertThat(opened.status()).as(opened.body().toString()).isEqualTo(201);
        UUID tabId = opened.id();
        assertThat(api.get("/api/v1/dining-tables", token, storeId).body().get(0).path("status").asText())
                .isEqualTo("OCCUPIED");

        Response withDish = api.post("/api/v1/tabs/" + tabId + "/items", token,
                Map.of("variantId", dishId, "quantity", "1", "notes", "ao ponto"), storeId);
        assertThat(withDish.status()).as(withDish.body().toString()).isEqualTo(200);
        UUID dishItemId = UUID.fromString(withDish.body().path("items").get(0).path("id").asText());
        Response withDrink = api.post("/api/v1/tabs/" + tabId + "/items", token,
                Map.of("variantId", drinkId, "quantity", "1"), storeId);
        UUID drinkItemId = UUID.fromString(withDrink.body().path("items").get(1).path("id").asText());

        Response sendDrink = api.post("/api/v1/tabs/" + tabId + "/send", token,
                Map.of("itemIds", List.of(drinkItemId)), storeId);
        assertThat(sendDrink.code()).isEqualTo("BUSINESS_RULE_VIOLATION");

        Response sent = api.post("/api/v1/tabs/" + tabId + "/send", token,
                Map.of("itemIds", List.of(dishItemId)), storeId);
        assertThat(sent.status()).as(sent.body().toString()).isEqualTo(200);
        assertThat(sent.body().path("items").get(0).path("status").asText()).isEqualTo("SENT");
        assertThat(sent.body().path("items").get(1).path("status").asText()).isEqualTo("PENDING");

        Response tickets = api.get("/api/v1/kitchen/tickets", token, storeId);
        assertThat(tickets.status()).isEqualTo(200);
        assertThat(tickets.body()).hasSize(1);
        UUID ticketId = UUID.fromString(tickets.body().get(0).path("id").asText());
        assertThat(tickets.body().get(0).path("items")).hasSize(1);

        Response changed = api.put("/api/v1/tabs/" + tabId + "/items/" + dishItemId, token,
                Map.of("quantity", "1", "notes", "ao ponto, sem sal"), storeId);
        assertThat(changed.body().path("items").get(0).path("alerted").asBoolean()).isTrue();
        Response kds = api.get("/api/v1/kitchen/tickets", token, storeId);
        assertThat(kds.body().get(0).path("alerted").asBoolean()).isTrue();

        assertThat(api.post("/api/v1/kitchen/tickets/" + ticketId + "/advance", token,
                Map.of("status", "PREPARING"), storeId).text("status")).isEqualTo("PREPARING");
        assertThat(api.post("/api/v1/kitchen/tickets/" + ticketId + "/advance", token,
                Map.of("status", "READY"), storeId).text("status")).isEqualTo("READY");
        assertThat(api.get("/api/v1/tabs/" + tabId, token, storeId).body().path("items").get(0).path("status").asText())
                .isEqualTo("READY");

        UUID registerId = api.post("/api/v1/cash/registers", token, Map.of("name", "Caixa salão"), storeId).id();
        api.post("/api/v1/cash/sessions", token, Map.of("registerId", registerId, "openingFund", "50.00"), storeId);
        UUID cashId = methodId(api.get("/api/v1/payment-methods", token, storeId), "CASH");
        Response closed = api.post("/api/v1/tabs/" + tabId + "/close", token, Map.of(
                "payments", List.of(Map.of("paymentMethodId", cashId, "amount", "58.80", "receivedAmount", "60.00"))),
                storeId, "tab-close-01");
        assertThat(closed.status()).as(closed.body().toString()).isEqualTo(200);
        assertThat(closed.text("status")).isEqualTo("CLOSED");
        assertThat(closed.body().path("sale").path("status").asText()).isEqualTo("COMPLETED");
        assertThat(closed.body().path("sale").hasNonNull("tabId")).isTrue();
        assertThat(api.get("/api/v1/dining-tables", token, storeId).body().get(0).path("status").asText())
                .isEqualTo("FREE");
        assertThat(qty(dishId)).isEqualByComparingTo("4.000");
        assertThat(qty(drinkId)).isEqualByComparingTo("4.000");

        Response replay = api.post("/api/v1/tabs/" + tabId + "/close", token, Map.of(
                "payments", List.of(Map.of("paymentMethodId", cashId, "amount", "58.80", "receivedAmount", "60.00"))),
                storeId, "tab-close-01");
        assertThat(replay.id()).isEqualTo(closed.id());
    }

    @Test
    void transferSplitReserveStationsAndPartialClose() {
        UUID tableA = api.post("/api/v1/dining-tables", token, Map.of("name", "A1", "seats", 2), storeId).id();
        UUID tableB = api.post("/api/v1/dining-tables", token, Map.of("name", "B1", "seats", 2, "posX", 120, "posY", 40),
                storeId).id();
        assertThat(api.post("/api/v1/dining-tables/" + tableB + "/reserve", token, null, storeId).text("status"))
                .isEqualTo("RESERVED");
        assertThat(api.post("/api/v1/dining-tables/" + tableB + "/unreserve", token, null, storeId).text("status"))
                .isEqualTo("FREE");

        UUID tabId = api.post("/api/v1/tabs", token, Map.of("type", "TABLE", "tableId", tableA, "covers", 1), storeId)
                .id();
        api.post("/api/v1/tabs/" + tabId + "/items", token, Map.of("variantId", dishId, "quantity", "1"), storeId);
        api.post("/api/v1/tabs/" + tabId + "/items", token, Map.of("variantId", drinkId, "quantity", "1"), storeId);
        UUID drinkItem = UUID.fromString(api.get("/api/v1/tabs/" + tabId, token, storeId)
                .body().path("items").get(1).path("id").asText());

        Response transferred = api.post("/api/v1/tabs/" + tabId + "/transfer", token, Map.of("tableId", tableB), storeId);
        assertThat(transferred.status()).as(transferred.body().toString()).isEqualTo(200);
        assertThat(api.get("/api/v1/dining-tables", token, storeId).body().get(0).path("status").asText())
                .isEqualTo("FREE");

        Response split = api.post("/api/v1/tabs/" + tabId + "/split", token, Map.of("itemIds", List.of(drinkItem)),
                storeId);
        assertThat(split.status()).as(split.body().toString()).isEqualTo(200);
        assertThat(split.text("type")).isEqualTo("TABLE");
        assertThat(split.text("tableId")).isEqualTo(tableB.toString());
        assertThat(split.body().path("items")).hasSize(1);

        Response stations = api.get("/api/v1/kitchen/stations", token, storeId);
        assertThat(stations.body()).hasSizeGreaterThanOrEqualTo(5);
        UUID stationId = UUID.fromString(stations.body().get(0).path("id").asText());
        Response renamed = api.put("/api/v1/kitchen/stations/" + stationId, token, Map.of(
                "name", "Hot kitchen", "code", stations.body().get(0).path("code").asText(),
                "alertAfterMinutes", 12, "sortOrder", 0,
                "version", stations.body().get(0).path("version").asLong()), storeId);
        assertThat(renamed.status()).as(renamed.body().toString()).isEqualTo(200);

        UUID registerId = api.post("/api/v1/cash/registers", token, Map.of("name", "Caixa 2"), storeId).id();
        api.post("/api/v1/cash/sessions", token, Map.of("registerId", registerId, "openingFund", "20.00"), storeId);
        UUID cashId = methodId(api.get("/api/v1/payment-methods", token, storeId), "CASH");
        UUID remainingDish = UUID.fromString(api.get("/api/v1/tabs/" + tabId, token, storeId)
                .body().path("items").get(0).path("id").asText());
        Response partial = api.post("/api/v1/tabs/" + tabId + "/close", token, Map.of(
                "itemIds", List.of(remainingDish),
                "payments", List.of(Map.of("paymentMethodId", cashId, "amount", "49.90"))),
                storeId, "tab-partial-01");
        assertThat(partial.status()).as(partial.body().toString()).isEqualTo(200);
        assertThat(partial.text("status")).isEqualTo("CLOSED");

        api.post("/api/v1/tabs/" + split.id() + "/cancel", token, null, storeId);
        assertThat(api.get("/api/v1/tabs/" + split.id(), token, storeId).text("status")).isEqualTo("CANCELLED");
    }

    @Test
    void waiterRegistersCustomerOnTheTabAndTheSaleEarnsPoints() {
        Response program = api.get("/api/v1/company/loyalty", token);
        Response enabled = api.put("/api/v1/company/loyalty", token, Map.of(
                "enabled", true, "reaisPerPoint", 10, "version", program.body().path("version").asLong()));
        assertThat(enabled.status()).as(enabled.body().toString()).isEqualTo(200);

        String waiterEmail = TestApi.uniqueEmail("garcom");
        api.createUser(token, waiterEmail, List.of("WAITER"), List.of(storeId));
        String waiter = api.activate(waiterEmail).token();
        String kitchenEmail = TestApi.uniqueEmail("cozinha");
        api.createUser(token, kitchenEmail, List.of("KITCHEN"), List.of(storeId));
        String kitchen = api.activate(kitchenEmail).token();

        Map<String, Object> ana = Map.of("name", "Ana Souza", "phone", "(11) 98888-7777", "document", "390.533.447-05");
        assertThat(api.post("/api/v1/customers", waiter, ana).status()).isEqualTo(403);
        assertThat(api.post("/api/v1/customers/quick", kitchen, ana).status()).isEqualTo(403);
        Response invalidCpf = api.post("/api/v1/customers/quick", waiter,
                Map.of("name", "Ana", "phone", "11988887777", "document", "111.111.111-11"));
        assertThat(invalidCpf.status()).isEqualTo(400);
        assertThat(invalidCpf.code()).isEqualTo("VALIDATION_ERROR");
        Response invalidPhone = api.post("/api/v1/customers/quick", waiter, Map.of("name", "Ana", "phone", "9888-7777"));
        assertThat(invalidPhone.status()).isEqualTo(400);

        Response created = api.post("/api/v1/customers/quick", waiter, ana);
        assertThat(created.status()).as(created.body().toString()).isEqualTo(201);
        UUID customerId = created.id();
        assertThat(created.body().has("phone")).isFalse();
        assertThat(created.body().has("document")).isFalse();
        Response duplicate = api.post("/api/v1/customers/quick", waiter,
                Map.of("name", "Outra Ana", "phone", "+55 11 98888-7777"));
        assertThat(duplicate.status()).isEqualTo(409);
        assertThat(duplicate.code()).isEqualTo("DUPLICATE_VALUE");
        Response found = api.get("/api/v1/customers?search=98888", waiter);
        assertThat(found.body().path("content").findValuesAsText("id")).contains(customerId.toString());

        UUID tabId = api.post("/api/v1/tabs", waiter, Map.of("type", "STANDALONE", "covers", 1), storeId).id();
        Response linked = api.put("/api/v1/tabs/" + tabId + "/customer", waiter, Map.of("customerId", customerId),
                storeId);
        assertThat(linked.status()).as(linked.body().toString()).isEqualTo(200);
        assertThat(linked.text("customerId")).isEqualTo(customerId.toString());
        assertThat(linked.text("customerName")).isEqualTo("Ana Souza");
        assertThat(linked.body().hasNonNull("customerDocument")).isFalse();
        assertThat(linked.body().toString()).doesNotContain("98888").doesNotContain("39053344705");
        assertThat(api.get("/api/v1/tabs/" + tabId, waiter, storeId).text("customerName")).isEqualTo("Ana Souza");
        Response unlinked = api.put("/api/v1/tabs/" + tabId + "/customer", waiter, java.util.Collections.singletonMap(
                "customerId", null), storeId);
        assertThat(unlinked.body().hasNonNull("customerId")).isFalse();
        assertThat(unlinked.body().hasNonNull("customerName")).isFalse();
        assertThat(api.put("/api/v1/tabs/" + tabId + "/customer", waiter, Map.of("customerId", UUID.randomUUID()),
                storeId).status()).isEqualTo(404);
        api.put("/api/v1/tabs/" + tabId + "/customer", waiter, Map.of("customerId", customerId), storeId);
        api.post("/api/v1/tabs/" + tabId + "/items", waiter, Map.of("variantId", dishId, "quantity", "1"), storeId);

        UUID registerId = api.post("/api/v1/cash/registers", token, Map.of("name", "Caixa cliente"), storeId).id();
        api.post("/api/v1/cash/sessions", token, Map.of("registerId", registerId, "openingFund", "10.00"), storeId);
        UUID cashId = methodId(api.get("/api/v1/payment-methods", token, storeId), "CASH");
        Response closed = api.post("/api/v1/tabs/" + tabId + "/close", token, Map.of(
                "payments", List.of(Map.of("paymentMethodId", cashId, "amount", "49.90"))), storeId, "tab-customer-01");
        assertThat(closed.status()).as(closed.body().toString()).isEqualTo(200);
        assertThat(closed.body().path("sale").path("customerId").asText()).isEqualTo(customerId.toString());

        Response file = api.get("/api/v1/customers/" + customerId, token);
        assertThat(file.body().path("purchaseCount").asLong()).isEqualTo(1);
        assertThat(file.body().path("loyaltyPoints").asInt()).isEqualTo(4);
        assertThat(file.text("phone")).isEqualTo("11988887777");
        assertThat(file.text("document")).isEqualTo("39053344705");

        UUID inactive = api.post("/api/v1/customers/quick", waiter,
                Map.of("name", "Bia", "phone", "11977776666")).id();
        api.post("/api/v1/customers/" + inactive + "/deactivate", token, null);
        Response opened = api.post("/api/v1/tabs", waiter, Map.of("type", "STANDALONE", "covers", 1,
                "customerId", inactive), storeId);
        assertThat(opened.status()).isEqualTo(422);
        Response withCustomer = api.post("/api/v1/tabs", waiter, Map.of("type", "STANDALONE", "covers", 1,
                "customerId", customerId), storeId);
        assertThat(withCustomer.status()).as(withCustomer.body().toString()).isEqualTo(201);
        assertThat(withCustomer.text("customerName")).isEqualTo("Ana Souza");
    }

    @Test
    void sendRoutesEachItemToItsStationAndAllShowsBoth() {
        Map<String, Object> barCategory = new java.util.LinkedHashMap<>();
        barCategory.put("name", "Bebidas " + UUID.randomUUID().toString().substring(0, 4));
        barCategory.put("kitchenStationCode", " bar ");
        Response drinks = api.post("/api/v1/catalog/categories", token, barCategory);
        assertThat(drinks.status()).as(drinks.body().toString()).isEqualTo(201);
        assertThat(drinks.text("kitchenStationCode")).isEqualTo("BAR");
        UUID cocktailCategory = catalog.category(token, "Coquetéis", drinks.id());

        UUID drink = productIn(cocktailCategory, "Caipirinha", null);
        UUID grilled = productIn(drinks.id(), "Espetinho de bebida", "GRILL");
        Response stations = api.get("/api/v1/kitchen/stations", token, storeId);
        UUID kitchenStation = stationId(stations, "KITCHEN");
        UUID barStation = stationId(stations, "BAR");
        UUID grillStation = stationId(stations, "GRILL");

        UUID tabId = api.post("/api/v1/tabs", token, Map.of("type", "STANDALONE", "covers", 1), storeId).id();
        api.post("/api/v1/tabs/" + tabId + "/items", token, Map.of("variantId", dishId, "quantity", "1"), storeId);
        api.post("/api/v1/tabs/" + tabId + "/items", token, Map.of("variantId", drink, "quantity", "1"), storeId);
        Response launched = api.post("/api/v1/tabs/" + tabId + "/items", token,
                Map.of("variantId", grilled, "quantity", "1"), storeId);
        Response sent = api.post("/api/v1/tabs/" + tabId + "/send", token, Map.of("itemIds",
                java.util.stream.StreamSupport.stream(launched.body().path("items").spliterator(), false)
                        .map(node -> node.path("id").asText()).toList()), storeId);
        assertThat(sent.status()).as(sent.body().toString()).isEqualTo(200);

        assertThat(names(api.get("/api/v1/kitchen/tickets?stationId=" + kitchenStation, token, storeId)))
                .containsExactly("Picanha");
        assertThat(names(api.get("/api/v1/kitchen/tickets?stationId=" + barStation, token, storeId)))
                .containsExactly("Caipirinha");
        assertThat(names(api.get("/api/v1/kitchen/tickets?stationId=" + grillStation, token, storeId)))
                .containsExactly("Espetinho de bebida");
        Response all = api.get("/api/v1/kitchen/tickets", token, storeId);
        assertThat(all.body()).hasSize(3);
        assertThat(names(all)).containsExactlyInAnyOrder("Picanha", "Caipirinha", "Espetinho de bebida");

        for (var node : stations.body()) {
            if ("BAR".equals(node.path("code").asText())) {
                api.post("/api/v1/kitchen/stations/" + node.path("id").asText() + "/deactivate", token, null, storeId);
            }
        }
        api.post("/api/v1/tabs/" + tabId + "/items", token, Map.of("variantId", drink, "quantity", "1"), storeId);
        Response again = api.get("/api/v1/tabs/" + tabId, token, storeId);
        String pending = java.util.stream.StreamSupport.stream(again.body().path("items").spliterator(), false)
                .filter(node -> "PENDING".equals(node.path("status").asText())).findFirst().orElseThrow()
                .path("id").asText();
        api.post("/api/v1/tabs/" + tabId + "/send", token, Map.of("itemIds", List.of(pending)), storeId);
        assertThat(names(api.get("/api/v1/kitchen/tickets?stationId=" + kitchenStation, token, storeId)))
                .containsExactlyInAnyOrder("Picanha", "Caipirinha");
    }

    private UUID productIn(UUID category, String name, String stationCode) {
        Map<String, Object> variant = CatalogFixtures.variant(null, null, "20.00");
        Map<String, Object> body = CatalogFixtures.productBody(category, name, List.of(variant));
        body.put("sendToKitchen", true);
        body.put("kitchenStationCode", stationCode);
        Response created = catalog.product(token, body);
        assertThat(created.body().path("kitchenStationCode").asText(null)).isEqualTo(stationCode);
        return UUID.fromString(created.body().path("variants").get(0).path("id").asText());
    }

    private static UUID stationId(Response stations, String code) {
        for (var node : stations.body()) {
            if (code.equals(node.path("code").asText())) {
                return UUID.fromString(node.path("id").asText());
            }
        }
        throw new AssertionError("Estação " + code + " não encontrada");
    }

    private static List<String> names(Response tickets) {
        assertThat(tickets.status()).as(tickets.body().toString()).isEqualTo(200);
        return java.util.stream.StreamSupport.stream(tickets.body().spliterator(), false)
                .flatMap(ticket -> java.util.stream.StreamSupport.stream(ticket.path("items").spliterator(), false))
                .map(item -> item.path("displayName").asText().replaceAll(" [0-9a-f]{4}$", ""))
                .toList();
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

    private java.math.BigDecimal qty(UUID variantId) {
        Response balances = api.get("/api/v1/stock/balances?size=50", token, storeId);
        for (var node : balances.body().path("content")) {
            if (variantId.toString().equals(node.path("variantId").asText())) {
                return node.path("quantity").decimalValue();
            }
        }
        throw new AssertionError("Saldo não encontrado para " + variantId);
    }
}
