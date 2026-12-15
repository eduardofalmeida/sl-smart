package com.slsmart.fiscal;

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
import org.springframework.http.ResponseEntity;

@IntegrationTest
class FiscalLgpdIntegrationTest {

    @Autowired
    private TestApi api;

    private CatalogFixtures catalog;
    private String token;
    private UUID storeId;
    private UUID drinkId;

    @BeforeEach
    void setUp() {
        catalog = new CatalogFixtures(api);
        TenantFixture tenant = api.onboard("Fis " + UUID.randomUUID().toString().substring(0, 6));
        token = tenant.ownerToken();
        storeId = tenant.storeId();
        UUID categoryId = catalog.category(token, "Bebidas", null);
        Map<String, Object> variant = CatalogFixtures.variant(null, null, "8.90");
        variant.put("costPrice", "1.00");
        Map<String, Object> body = CatalogFixtures.productBody(categoryId,
                "Pilsen " + UUID.randomUUID().toString().substring(0, 4), List.of(variant));
        body.put("sendToKitchen", false);
        body.put("trackStock", true);
        drinkId = UUID.fromString(catalog.product(token, body).body().path("variants").get(0).path("id").asText());
        api.post("/api/v1/stock/movements", token, Map.of(
                "variantId", drinkId, "reason", "PURCHASE", "quantity", "5", "unitCost", "3.00"), storeId);
    }

    @Test
    void mockIssueNeverValidAndCustomerAnonymize() {
        Response provider = api.get("/api/v1/fiscal/provider", token, storeId);
        assertThat(provider.status()).isEqualTo(200);
        assertThat(provider.text("provider")).isEqualTo("mock");

        UUID registerId = api.post("/api/v1/cash/registers", token, Map.of("name", "Caixa fiscal"), storeId).id();
        api.post("/api/v1/cash/sessions", token, Map.of("registerId", registerId, "openingFund", "80.00"), storeId);
        Response methods = api.get("/api/v1/payment-methods", token, storeId);
        UUID cashId = methodId(methods, "CASH");

        Response sale = api.post("/api/v1/offline/sales", token, Map.of(
                "items", List.of(Map.of("variantId", drinkId, "quantity", "1")),
                "payments", List.of(Map.of("paymentMethodId", cashId, "amount", "8.90", "receivedAmount", "10.00"))),
                storeId, "fis-sale-01");
        assertThat(sale.status()).as(sale.body().toString()).isEqualTo(201);

        Response issued = api.post("/api/v1/fiscal/documents", token, Map.of("saleId", sale.id(), "kind", "NFCE"),
                storeId);
        assertThat(issued.status()).as(issued.body().toString()).isEqualTo(201);
        assertThat(issued.body().path("mock").asBoolean()).isTrue();
        assertThat(issued.body().path("valid").asBoolean()).isFalse();
        assertThat(issued.text("xml")).contains("NÃO É EMISSÃO FISCAL VÁLIDA");

        Response replay = api.post("/api/v1/fiscal/documents", token, Map.of("saleId", sale.id(), "kind", "NFCE"),
                storeId);
        assertThat(replay.code()).isEqualTo("BUSINESS_RULE_VIOLATION");

        ResponseEntity<byte[]> pdf = api.download("/api/v1/fiscal/documents/" + issued.id() + "/pdf", token,
                Map.of("X-Store-Id", storeId.toString()));
        assertThat(pdf.getStatusCode().value()).isEqualTo(200);
        assertThat(pdf.getBody()).isNotEmpty();

        Response cancelled = api.post("/api/v1/fiscal/documents/" + issued.id() + "/cancel", token,
                Map.of("reason", "teste"), storeId);
        assertThat(cancelled.status()).as(cancelled.body().toString()).isEqualTo(200);
        assertThat(cancelled.text("status")).isEqualTo("CANCELLED");

        Response unused = api.post("/api/v1/fiscal/documents/unused", token,
                Map.of("kind", "SAT", "number", 99, "series", 1), storeId);
        assertThat(unused.status()).as(unused.body().toString()).isEqualTo(201);
        assertThat(unused.text("status")).isEqualTo("UNUSED");

        Response listed = api.get("/api/v1/fiscal/documents", token, storeId);
        assertThat(listed.status()).isEqualTo(200);
        assertThat(listed.body().path("content").isArray()).isTrue();
        assertThat(listed.body().path("content")).hasSizeGreaterThanOrEqualTo(2);

        Response customer = api.post("/api/v1/customers", token, Map.of(
                "name", "Ana Fiscal",
                "document", "39053344705",
                "email", "ana.fiscal@example.com",
                "phone", "11988887777",
                "marketingConsent", true));
        assertThat(customer.status()).as(customer.body().toString()).isEqualTo(201);

        Response exported = api.get("/api/v1/customers/" + customer.id() + "/export", token);
        assertThat(exported.status()).as(exported.body().toString()).isEqualTo(200);
        assertThat(exported.text("email")).isEqualTo("ana.fiscal@example.com");
        assertThat(exported.text("document")).isEqualTo("39053344705");

        Response anonymized = api.post("/api/v1/customers/" + customer.id() + "/anonymize", token, Map.of());
        assertThat(anonymized.status()).as(anonymized.body().toString()).isEqualTo(200);
        assertThat(anonymized.text("name")).isEqualTo("Cliente anonimizado");
        assertThat(anonymized.body().path("active").asBoolean()).isFalse();
        assertThat(anonymized.body().path("document").isMissingNode()
                || anonymized.body().path("document").isNull()).isTrue();

        Response again = api.post("/api/v1/customers/" + customer.id() + "/anonymize", token, Map.of());
        assertThat(again.code()).isEqualTo("BUSINESS_RULE_VIOLATION");
    }

    private static UUID methodId(Response methods, String type) {
        for (var node : methods.body()) {
            if (type.equals(node.path("kind").asText())) {
                return UUID.fromString(node.path("id").asText());
            }
        }
        throw new AssertionError("forma " + type + " não encontrada: " + methods.body());
    }
}
