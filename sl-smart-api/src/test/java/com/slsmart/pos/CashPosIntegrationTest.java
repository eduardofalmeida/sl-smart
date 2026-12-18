package com.slsmart.pos;

import static org.assertj.core.api.Assertions.assertThat;

import com.slsmart.support.CatalogFixtures;
import com.slsmart.support.IntegrationTest;
import com.slsmart.support.TestApi;
import com.slsmart.support.TestApi.Response;
import com.slsmart.support.TestApi.TenantFixture;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

@IntegrationTest
class CashPosIntegrationTest {

    @Autowired
    private TestApi api;

    private CatalogFixtures catalog;
    private TenantFixture tenant;
    private String token;
    private UUID storeId;
    private UUID categoryId;
    private UUID variantId;

    @BeforeEach
    void setUp() {
        catalog = new CatalogFixtures(api);
        tenant = api.onboard("Adega PDV " + UUID.randomUUID().toString().substring(0, 6));
        token = tenant.ownerToken();
        storeId = tenant.storeId();
        categoryId = catalog.category(token, "Bebidas", null);
        variantId = trackedProduct("Pilsen " + UUID.randomUUID().toString().substring(0, 4));
        api.post("/api/v1/stock/movements", token, Map.of(
                "variantId", variantId, "reason", "PURCHASE", "quantity", "5", "unitCost", "4.00"), storeId);
    }

    @Test
    void saleRequiresOpenCashThenDeductsStockAndBlindCloseRevealsDifference() {
        Response withoutCash = api.post("/api/v1/sales", token, Map.of(
                "items", List.of(Map.of("variantId", variantId, "quantity", "1"))), storeId, "sale-no-cash-01");
        assertThat(withoutCash.code()).isEqualTo("BUSINESS_RULE_VIOLATION");

        Response context = api.get("/api/v1/pos/context", token, storeId);
        assertThat(context.status()).isEqualTo(200);
        UUID registerId = openRegister();
        Response opened = api.post("/api/v1/cash/sessions", token, Map.of(
                "registerId", registerId, "openingFund", "100.00"), storeId);
        assertThat(opened.status()).isEqualTo(201);
        assertThat(opened.body().hasNonNull("expectedCash")).isFalse();
        UUID sessionId = opened.id();

        Response methods = api.get("/api/v1/payment-methods", token, storeId);
        UUID cashId = methodId(methods, "CASH");
        Response sale = api.post("/api/v1/sales", token, Map.of(
                "items", List.of(Map.of("variantId", variantId, "quantity", "1")),
                "payments", List.of(Map.of("paymentMethodId", cashId, "amount", "8.90", "receivedAmount", "10.00"))),
                storeId, "sale-cash-01");
        assertThat(sale.status()).as(sale.body().toString()).isEqualTo(201);
        assertThat(sale.text("status")).isEqualTo("COMPLETED");
        assertThat(sale.body().path("changeAmount").decimalValue()).isEqualByComparingTo("1.10");
        assertThat(qty()).isEqualByComparingTo("4.000");

        Response replay = api.post("/api/v1/sales", token, Map.of(
                "items", List.of(Map.of("variantId", variantId, "quantity", "1")),
                "payments", List.of(Map.of("paymentMethodId", cashId, "amount", "8.90", "receivedAmount", "10.00"))),
                storeId, "sale-cash-01");
        assertThat(replay.id()).isEqualTo(sale.id());
        assertThat(qty()).isEqualByComparingTo("4.000");

        Response current = api.get("/api/v1/cash/sessions/current", token, storeId);
        assertThat(current.body().hasNonNull("expectedCash")).isFalse();
        Response closed = api.post("/api/v1/cash/sessions/" + sessionId + "/close", token,
                Map.of("countedCash", "108.90"), storeId);
        assertThat(closed.status()).isEqualTo(200);
        assertThat(closed.body().path("expectedCash").decimalValue()).isEqualByComparingTo("108.90");
        assertThat(closed.body().path("difference").decimalValue()).isEqualByComparingTo("0.00");
    }

    @Test
    void saleCategoriesAreOpenToWaitersButNotToKitchen() {
        String waiterEmail = TestApi.uniqueEmail("garcom");
        api.createUser(token, waiterEmail, List.of("WAITER"), List.of(storeId));
        String kitchenEmail = TestApi.uniqueEmail("cozinha");
        api.createUser(token, kitchenEmail, List.of("KITCHEN"), List.of(storeId));

        String waiterToken = api.activate(waiterEmail).token();
        Response waiter = api.get("/api/v1/pos/categories", waiterToken, storeId);
        Response waiterContext = api.get("/api/v1/pos/context", waiterToken, storeId);
        Response kitchen = api.get("/api/v1/pos/categories", api.activate(kitchenEmail).token(), storeId);

        assertThat(waiter.status()).as(waiter.body().toString()).isEqualTo(200);
        assertThat(waiter.body().findValuesAsText("id")).contains(categoryId.toString());
        assertThat(waiterContext.status()).isEqualTo(403);
        assertThat(kitchen.status()).isEqualTo(403);
    }

    @Test
    void pixStaysPendingUntilOperatorConfirmsAndSuspendPaysLater() {
        UUID registerId = openRegister();
        api.post("/api/v1/cash/sessions", token, Map.of("registerId", registerId, "openingFund", "20.00"), storeId);
        UUID pixId = methodId(api.get("/api/v1/payment-methods", token, storeId), "PIX");
        UUID cashId = methodId(api.get("/api/v1/payment-methods", token, storeId), "CASH");

        Response pixSale = api.post("/api/v1/sales", token, Map.of(
                "items", List.of(Map.of("variantId", variantId, "quantity", "1")),
                "payments", List.of(Map.of("paymentMethodId", pixId, "amount", "8.90"))),
                storeId, "sale-pix-01");
        assertThat(pixSale.text("status")).isEqualTo("AWAITING_PAYMENT");
        assertThat(qty()).isEqualByComparingTo("4.000");
        UUID paymentId = UUID.fromString(pixSale.body().path("payments").get(0).path("id").asText());
        Response confirmed = api.post("/api/v1/payments/" + paymentId + "/confirm", token, null, storeId);
        assertThat(confirmed.text("status")).isEqualTo("COMPLETED");

        Response suspended = api.post("/api/v1/sales", token, Map.of(
                "items", List.of(Map.of("variantId", variantId, "quantity", "1"))), storeId, "sale-susp-01");
        assertThat(suspended.text("status")).isEqualTo("SUSPENDED");
        assertThat(qty()).isEqualByComparingTo("4.000");
        Response paid = api.post("/api/v1/sales/" + suspended.id() + "/pay", token, Map.of(
                "payments", List.of(Map.of("paymentMethodId", cashId, "amount", "8.90"))), storeId, "sale-susp-pay-01");
        assertThat(paid.text("status")).isEqualTo("COMPLETED");
        assertThat(qty()).isEqualByComparingTo("3.000");
    }

    @Test
    void mixedCashAndCardEqualsTotal() {
        UUID registerId = openRegister();
        api.post("/api/v1/cash/sessions", token, Map.of("registerId", registerId, "openingFund", "30.00"), storeId);
        UUID cashId = methodId(api.get("/api/v1/payment-methods", token, storeId), "CASH");
        UUID debitId = methodId(api.get("/api/v1/payment-methods", token, storeId), "DEBIT");
        Response sale = api.post("/api/v1/sales", token, Map.of(
                "items", List.of(Map.of("variantId", variantId, "quantity", "1")),
                "payments", List.of(
                        Map.of("paymentMethodId", cashId, "amount", "3.90", "receivedAmount", "3.90"),
                        Map.of("paymentMethodId", debitId, "amount", "5.00"))),
                storeId, "sale-mixed-01");
        assertThat(sale.status()).as(sale.body().toString()).isEqualTo(201);
        assertThat(sale.text("status")).isEqualTo("COMPLETED");
        Response current = api.get("/api/v1/cash/sessions/current", token, storeId);
        assertThat(current.body().hasNonNull("expectedCash")).isFalse();
        Response closed = api.post("/api/v1/cash/sessions/" + current.id() + "/close", token,
                Map.of("countedCash", "33.90"), storeId);
        assertThat(closed.body().path("expectedCash").decimalValue()).isEqualByComparingTo("33.90");
    }

    @Test
    void supplyReopenCancelAndMaintenance() {
        UUID registerId = openRegister();
        Response opened = api.post("/api/v1/cash/sessions", token, Map.of(
                "registerId", registerId, "openingFund", "20.00"), storeId);
        assertThat(opened.status()).isEqualTo(201);
        Response supplied = api.post("/api/v1/cash/sessions/" + opened.id() + "/supply", token,
                Map.of("amount", "5.00", "notes", "troco"), storeId);
        assertThat(supplied.status()).isEqualTo(200);
        UUID cashId = methodId(api.get("/api/v1/payment-methods", token, storeId), "CASH");
        Response sale = api.post("/api/v1/sales", token, Map.of(
                "items", List.of(Map.of("variantId", variantId, "quantity", "1")),
                "payments", List.of(Map.of("paymentMethodId", cashId, "amount", "8.90", "receivedAmount", "8.90"))),
                storeId, "sale-cancel-01");
        assertThat(sale.status()).isEqualTo(201);
        assertThat(qty()).isEqualByComparingTo("4.000");
        Response cancelled = api.post("/api/v1/sales/" + sale.id() + "/cancel", token,
                Map.of("reason", "cliente desistiu"), storeId);
        assertThat(cancelled.text("status")).isEqualTo("CANCELLED");
        assertThat(qty()).isEqualByComparingTo("5.000");

        Response renamed = api.put("/api/v1/cash/registers/" + registerId, token,
                Map.of("name", "PDV Balcão", "version", 0), storeId);
        assertThat(renamed.status()).as(renamed.body().toString()).isEqualTo(200);
        Response method = api.post("/api/v1/payment-methods", token,
                Map.of("name", "PIX Loja", "kind", "PIX", "opensDrawer", false, "requiresConfirmation", false, "sortOrder", 9));
        assertThat(method.status()).isEqualTo(201);
        Response updated = api.put("/api/v1/payment-methods/" + method.id(), token, Map.of(
                "name", "PIX Loja 2", "kind", "PIX", "opensDrawer", false, "requiresConfirmation", true,
                "sortOrder", 9, "version", method.body().path("version").asLong()));
        assertThat(updated.status()).isEqualTo(200);
        assertThat(api.post("/api/v1/payment-methods/" + method.id() + "/deactivate", token, null).status()).isEqualTo(200);
        assertThat(api.post("/api/v1/pos/favorites", token, Map.of("variantId", variantId), storeId).status()).isEqualTo(200);
        assertThat(api.get("/api/v1/pos/items/" + variantId, token, storeId).status()).isEqualTo(200);

        Response closed = api.post("/api/v1/cash/sessions/" + opened.id() + "/close", token,
                Map.of("countedCash", "16.10"), storeId);
        assertThat(closed.status()).isEqualTo(200);
        Response reopened = api.post("/api/v1/cash/sessions/" + opened.id() + "/reopen", token,
                Map.of("reason", "diferença a conferir"), storeId);
        assertThat(reopened.status()).as(reopened.body().toString()).isEqualTo(200);
        assertThat(reopened.text("status")).isEqualTo("OPEN");
    }

    @Test
    void lastUnitCannotBeSoldTwiceWhenStoreBlocksShortage() throws Exception {
        // Com a regra padrão (WARN, D-126) a venda sem saldo é permitida; a garantia de concorrência vale no BLOCK.
        assertThat(api.put("/api/v1/stock/settings", token, Map.of("shortagePolicy", "BLOCK"), storeId).status())
                .isEqualTo(200);
        UUID registerId = openRegister();
        api.post("/api/v1/cash/sessions", token, Map.of("registerId", registerId, "openingFund", "10.00"), storeId);
        api.post("/api/v1/stock/movements", token, Map.of(
                "variantId", variantId, "reason", "LOSS", "quantity", "4"), storeId);
        UUID cashId = methodId(api.get("/api/v1/payment-methods", token, storeId), "CASH");
        Map<String, Object> body = Map.of(
                "items", List.of(Map.of("variantId", variantId, "quantity", "1")),
                "payments", List.of(Map.of("paymentMethodId", cashId, "amount", "8.90")));
        ExecutorService pool = Executors.newFixedThreadPool(2);
        CountDownLatch start = new CountDownLatch(1);
        Future<Response> first = pool.submit(() -> {
            start.await();
            return api.post("/api/v1/sales", token, body, storeId, "sale-race-a");
        });
        Future<Response> second = pool.submit(() -> {
            start.await();
            return api.post("/api/v1/sales", token, body, storeId, "sale-race-b");
        });
        start.countDown();
        Response a = first.get(20, TimeUnit.SECONDS);
        Response b = second.get(20, TimeUnit.SECONDS);
        pool.shutdownNow();
        List<Integer> statuses = List.of(a.status(), b.status());
        assertThat(statuses).contains(201);
        assertThat(statuses.stream().filter(status -> status != 201).toList()).isNotEmpty();
        assertThat(qty()).isEqualByComparingTo("0");
    }

    private UUID openRegister() {
        Response created = api.post("/api/v1/cash/registers", token, Map.of("name", "PDV 1"), storeId);
        assertThat(created.status()).as(created.body().toString()).isEqualTo(201);
        return created.id();
    }

    private UUID methodId(Response methods, String kind) {
        for (var node : methods.body()) {
            if (kind.equals(node.path("kind").asText())) {
                return UUID.fromString(node.path("id").asText());
            }
        }
        throw new AssertionError("Forma " + kind + " não encontrada: " + methods.body());
    }

    private UUID trackedProduct(String name) {
        Map<String, Object> variant = CatalogFixtures.variant(null, null, "8.90");
        variant.put("costPrice", "4.00");
        Map<String, Object> body = CatalogFixtures.productBody(categoryId, name, List.of(variant));
        body.put("trackStock", true);
        Response created = catalog.product(token, body);
        return UUID.fromString(created.body().path("variants").get(0).path("id").asText());
    }

    private java.math.BigDecimal qty() {
        Response balances = api.get("/api/v1/stock/balances", token, storeId);
        return balances.body().path("content").get(0).path("quantity").decimalValue();
    }
}
