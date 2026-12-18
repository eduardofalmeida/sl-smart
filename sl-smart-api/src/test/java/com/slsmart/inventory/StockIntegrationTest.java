package com.slsmart.inventory;

import static org.assertj.core.api.Assertions.assertThat;

import com.slsmart.support.CatalogFixtures;
import com.slsmart.support.Cnpjs;
import com.slsmart.support.IntegrationTest;
import com.slsmart.support.TestApi;
import com.slsmart.support.TestApi.Response;
import com.slsmart.support.TestApi.TenantFixture;
import java.util.LinkedHashMap;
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
class StockIntegrationTest {

    @Autowired
    private TestApi api;

    private CatalogFixtures catalog;
    private TenantFixture tenant;
    private String token;
    private UUID storeId;
    private UUID variantId;
    private UUID categoryId;

    @BeforeEach
    void setUp() {
        catalog = new CatalogFixtures(api);
        tenant = api.onboard("Adega Est " + UUID.randomUUID().toString().substring(0, 6));
        token = tenant.ownerToken();
        storeId = tenant.storeId();
        categoryId = catalog.category(token, "Bebidas", null);
        variantId = trackedProduct("Pilsen " + UUID.randomUUID().toString().substring(0, 4));
    }

    @Test
    void movementsUpdateBalanceAverageRejectNegativeAndStayPerStore() {
        UUID otherStore = api.createStore(token, "Filial " + UUID.randomUUID().toString().substring(0, 4));
        token = relogin();
        Response purchase = api.post("/api/v1/stock/movements", token, Map.of(
                "variantId", variantId, "reason", "PURCHASE", "quantity", "10", "unitCost", "4.00"), storeId);
        Response bonus = api.post("/api/v1/stock/movements", token, Map.of(
                "variantId", variantId, "reason", "BONUS", "quantity", "2", "unitCost", "6.00"), storeId);
        Response loss = api.post("/api/v1/stock/movements", token, Map.of(
                "variantId", variantId, "reason", "LOSS", "quantity", "1"), storeId);
        Response tooMuch = api.post("/api/v1/stock/movements", token, Map.of(
                "variantId", variantId, "reason", "LOSS", "quantity", "99"), storeId);
        Response other = api.post("/api/v1/stock/movements", token, Map.of(
                "variantId", variantId, "reason", "PURCHASE", "quantity", "3", "unitCost", "5.00"), otherStore);
        Response sale = api.post("/api/v1/stock/movements", token, Map.of(
                "variantId", variantId, "reason", "SALE", "quantity", "1"), storeId);
        Response balances = api.get("/api/v1/stock/balances", token, storeId);
        Response otherBalances = api.get("/api/v1/stock/balances", token, otherStore);
        Response alerts = api.get("/api/v1/stock/alerts", token, storeId);
        Response lowOnly = api.get("/api/v1/stock/balances?alertsOnly=true", token, storeId);
        Response lowSearch = api.get("/api/v1/stock/balances?alertsOnly=true&search=Inexistente", token, storeId);

        assertThat(purchase.status()).isEqualTo(201);
        assertThat(bonus.status()).isEqualTo(201);
        assertThat(loss.status()).isEqualTo(201);
        assertThat(tooMuch.code()).isEqualTo("BUSINESS_RULE_VIOLATION");
        assertThat(other.status()).isEqualTo(201);
        assertThat(sale.code()).isEqualTo("BUSINESS_RULE_VIOLATION");
        assertThat(balances.body().path("content").get(0).path("quantity").decimalValue())
                .isEqualByComparingTo("11.000");
        assertThat(balances.body().path("content").get(0).path("avgCost").decimalValue())
                .isEqualByComparingTo("4.33");
        assertThat(otherBalances.body().path("content").get(0).path("quantity").decimalValue())
                .isEqualByComparingTo("3.000");
        assertThat(alerts.status()).as(alerts.body().toString()).isEqualTo(200);
        assertThat(lowOnly.status()).as(lowOnly.body().toString()).isEqualTo(200);
        assertThat(lowSearch.status()).as(lowSearch.body().toString()).isEqualTo(200);
        assertThat(lowSearch.body().path("content")).isEmpty();
    }

    @Test
    void transferMovesStockBetweenStoresAndInventoryCorrects() {
        api.post("/api/v1/stock/movements", token, Map.of(
                "variantId", variantId, "reason", "PURCHASE", "quantity", "5", "unitCost", "4.00"), storeId);
        UUID destination = api.createStore(token, "Praia " + UUID.randomUUID().toString().substring(0, 4));
        token = relogin();
        Response created = api.post("/api/v1/stock/transfers", token, Map.of(
                "destinationStoreId", destination,
                "items", List.of(Map.of("variantId", variantId, "quantity", "2"))), storeId);
        assertThat(created.status()).isEqualTo(201);
        assertThat(created.text("status")).isEqualTo("IN_TRANSIT");
        assertThat(qty(storeId)).isEqualByComparingTo("3.000");
        assertThat(qty(destination)).isEqualByComparingTo("0");

        Response received = api.post("/api/v1/stock/transfers/" + created.id() + "/receive", token, null, destination);
        assertThat(received.status()).isEqualTo(200);
        assertThat(qty(destination)).isEqualByComparingTo("2.000");

        Response count = api.post("/api/v1/stock/counts", token, Map.of(
                "items", List.of(Map.of("variantId", variantId, "countedQuantity", "1"))), storeId);
        assertThat(count.status()).isEqualTo(201);
        Response applied = api.post("/api/v1/stock/counts/" + count.id() + "/apply", token, null, storeId);
        assertThat(applied.status()).isEqualTo(200);
        assertThat(qty(storeId)).isEqualByComparingTo("1.000");
    }

    @Test
    void purchaseOrderReceiveUpdatesStockAndAverage() {
        Response supplier = api.post("/api/v1/suppliers", token, Map.of("name", "Ambev " + UUID.randomUUID()));
        assertThat(supplier.status()).isEqualTo(201);
        Response duplicate = api.post("/api/v1/suppliers", token, Map.of("name", supplier.text("name")));
        assertThat(duplicate.code()).isEqualTo("DUPLICATE_VALUE");

        Map<String, Object> order = new LinkedHashMap<>();
        order.put("supplierId", supplier.id());
        order.put("items", List.of(Map.of("variantId", variantId, "quantity", "10", "unitCost", "5.00")));
        Response created = api.post("/api/v1/purchase-orders", token, order, storeId);
        assertThat(created.status()).isEqualTo(201);
        UUID itemId = UUID.fromString(created.body().path("items").get(0).path("id").asText());
        Response received = api.post("/api/v1/purchase-orders/" + created.id() + "/receive", token,
                Map.of("items", List.of(Map.of("itemId", itemId, "quantity", "10", "lotCode", "L-1",
                        "expiryDate", "2026-12-31"))), storeId);
        assertThat(received.status()).isEqualTo(200);
        assertThat(received.text("status")).isEqualTo("RECEIVED");
        assertThat(qty(storeId)).isEqualByComparingTo("10.000");
        Response balances = api.get("/api/v1/stock/balances", token, storeId);
        assertThat(balances.body().path("content").get(0).path("avgCost").decimalValue())
                .isEqualByComparingTo("5.00");
        assertThat(balances.body().path("content").get(0).path("lots").get(0).path("lotCode").asText()).isEqualTo("L-1");
    }

    @Test
    void isolationBetweenTenantsAndConcurrentLastUnit() throws Exception {
        TenantFixture other = api.onboard("Outra " + UUID.randomUUID().toString().substring(0, 6));
        Response foreign = api.get("/api/v1/stock/balances", other.ownerToken(), storeId);
        assertThat(foreign.code()).isIn("STORE_ACCESS_DENIED", "FORBIDDEN");

        api.post("/api/v1/stock/movements", token, Map.of(
                "variantId", variantId, "reason", "PURCHASE", "quantity", "1", "unitCost", "4.00"), storeId);
        ExecutorService pool = Executors.newFixedThreadPool(2);
        CountDownLatch start = new CountDownLatch(1);
        Map<String, Object> loss = Map.of("variantId", variantId, "reason", "LOSS", "quantity", "1");
        Future<Response> first = pool.submit(() -> {
            start.await(5, TimeUnit.SECONDS);
            return api.post("/api/v1/stock/movements", token, loss, storeId);
        });
        Future<Response> second = pool.submit(() -> {
            start.await(5, TimeUnit.SECONDS);
            return api.post("/api/v1/stock/movements", token, loss, storeId);
        });
        start.countDown();
        List<Integer> statuses = List.of(first.get(30, TimeUnit.SECONDS).status(),
                second.get(30, TimeUnit.SECONDS).status());
        pool.shutdownNow();
        assertThat(statuses).contains(201);
        assertThat(statuses).containsAnyOf(422, 409);
        assertThat(qty(storeId)).isEqualByComparingTo("0");
    }

    @Test
    void supplierDocumentIsUniqueAndInactiveBlocksPurchase() {
        String document = Cnpjs.random();
        Response first = api.post("/api/v1/suppliers", token, Map.of("name", "Fornecedor A", "document", document));
        Response sameDoc = api.post("/api/v1/suppliers", token, Map.of("name", "Fornecedor B", "document", document));
        assertThat(first.status()).isEqualTo(201);
        assertThat(sameDoc.code()).isEqualTo("DUPLICATE_VALUE");
        api.post("/api/v1/suppliers/" + first.id() + "/deactivate", token, null);
        Response order = api.post("/api/v1/purchase-orders", token, Map.of(
                "supplierId", first.id(),
                "items", List.of(Map.of("variantId", variantId, "quantity", "1", "unitCost", "1.00"))), storeId);
        assertThat(order.code()).isEqualTo("BUSINESS_RULE_VIOLATION");
    }

    private UUID trackedProduct(String name) {
        Map<String, Object> variant = CatalogFixtures.variant(null, null, "8.90");
        variant.put("costPrice", "4.00");
        Map<String, Object> body = CatalogFixtures.productBody(categoryId, name, List.of(variant));
        body.put("trackStock", true);
        body.put("minStock", "20");
        Response created = catalog.product(token, body);
        return UUID.fromString(created.body().path("variants").get(0).path("id").asText());
    }

    private String relogin() {
        return api.loginOk(tenant.ownerEmail(), TestApi.USER_PASSWORD).token();
    }

    private java.math.BigDecimal qty(UUID store) {
        Response balances = api.get("/api/v1/stock/balances", token, store);
        assertThat(balances.status()).as(balances.body().toString()).isEqualTo(200);
        var content = balances.body().path("content");
        if (content.isEmpty()) {
            return java.math.BigDecimal.ZERO;
        }
        return content.get(0).path("quantity").decimalValue();
    }
}
