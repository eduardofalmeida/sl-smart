package com.slsmart.whatsapp;

import static org.assertj.core.api.Assertions.assertThat;

import com.slsmart.support.CatalogFixtures;
import com.slsmart.support.IntegrationTest;
import com.slsmart.support.TestApi;
import com.slsmart.support.TestApi.Response;
import com.slsmart.support.TestApi.TenantFixture;
import com.fasterxml.jackson.databind.JsonNode;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

@IntegrationTest
class DailySummaryIntegrationTest {

    @Autowired
    private TestApi api;

    private TenantFixture tenant;
    private String token;
    private UUID storeId;
    private UUID variantId;

    @BeforeEach
    void setUp() {
        CatalogFixtures catalog = new CatalogFixtures(api);
        tenant = api.onboard("Bar Resumo " + UUID.randomUUID().toString().substring(0, 6));
        token = tenant.ownerToken();
        storeId = tenant.storeId();
        UUID categoryId = catalog.category(token, "Bebidas", null);
        Map<String, Object> variant = CatalogFixtures.variant(null, null, "10.00");
        variant.put("costPrice", "4.00");
        Map<String, Object> body = CatalogFixtures.productBody(categoryId, "Chopp", List.of(variant));
        body.put("trackStock", true);
        Response created = catalog.product(token, body);
        variantId = UUID.fromString(created.body().path("variants").get(0).path("id").asText());
    }

    @Test
    void recipientNeedsConsentAndValidPhone() {
        Response noConsent = api.post("/api/v1/daily-summary/recipients", token, Map.of(
                "name", "Dono", "phone", "11 91234-5678", "models", List.of("FINANCIAL")), storeId);
        assertThat(noConsent.status()).isEqualTo(422);
        assertThat(noConsent.body().toString()).contains("consent");

        Response badPhone = api.post("/api/v1/daily-summary/recipients", token, Map.of(
                "name", "Dono", "phone", "1234", "models", List.of("FINANCIAL"), "consent", true), storeId);
        assertThat(badPhone.status()).isEqualTo(422);
        assertThat(badPhone.body().toString()).contains("phone");

        Response created = api.post("/api/v1/daily-summary/recipients", token, Map.of(
                "name", "Dono", "phone", "(11) 91234-5678", "models", List.of("FINANCIAL", "STOCK"),
                "consent", true), storeId);
        assertThat(created.status()).as(created.body().toString()).isEqualTo(201);
        assertThat(created.text("phone")).isEqualTo("5511912345678");
        assertThat(created.body().hasNonNull("consentAt")).isTrue();

        Response duplicate = api.post("/api/v1/daily-summary/recipients", token, Map.of(
                "name", "Outro", "phone", "5511912345678", "models", List.of("OPERATIONS"), "consent", true), storeId);
        assertThat(duplicate.status()).isEqualTo(422);

        Response changedPhone = api.put("/api/v1/daily-summary/recipients/" + created.id(), token, Map.of(
                "name", "Dono", "phone", "11 99999-0000", "models", List.of("FINANCIAL")), storeId);
        assertThat(changedPhone.status()).as("trocar telefone exige consentimento").isEqualTo(422);
        Response renamed = api.put("/api/v1/daily-summary/recipients/" + created.id(), token, Map.of(
                "name", "Sócio", "phone", "5511912345678", "models", List.of("OPERATIONS"), "active", true), storeId);
        assertThat(renamed.status()).isEqualTo(200);
        assertThat(renamed.body().path("models").toString()).isEqualTo("[\"OPERATIONS\"]");

        TenantFixture other = api.onboard("Outro " + UUID.randomUUID().toString().substring(0, 6));
        assertThat(api.get("/api/v1/daily-summary/recipients", other.ownerToken(), other.storeId()).body()).isEmpty();
        assertThat(api.put("/api/v1/daily-summary/recipients/" + created.id(), other.ownerToken(), Map.of(
                "name", "X", "phone", "5511912345678", "models", List.of("FINANCIAL")), other.storeId()).status())
                .isEqualTo(404);
        assertThat(api.get("/api/v1/daily-summary/recipients", token, storeId).body()).hasSize(1);
        assertThat(api.delete("/api/v1/daily-summary/recipients/" + created.id(), token, storeId).status())
                .isEqualTo(204);
    }

    @Test
    void closingLastCashSendsOncePerDayModelAndRecipientAndManualResendIsExplicit() {
        api.post("/api/v1/daily-summary/recipients", token, Map.of(
                "name", "Dono", "phone", "11 91234-5678", "models", List.of("FINANCIAL", "STOCK", "OPERATIONS"),
                "consent", true), storeId);
        api.post("/api/v1/daily-summary/recipients", token, Map.of(
                "name", "Gerente", "phone", "11 98888-7777", "models", List.of("FINANCIAL"), "consent", true), storeId);
        api.post("/api/v1/stock/movements", token, Map.of(
                "variantId", variantId, "reason", "PURCHASE", "quantity", "10", "unitCost", "4.00"), storeId);

        String email = TestApi.uniqueEmail("caixa");
        api.createUser(token, email, List.of("CASHIER"), List.of(storeId));
        String cashier = api.activate(email).token();
        UUID first = openSession("PDV 1", token);
        UUID second = openSession("PDV 2", cashier);
        UUID cashId = methodId("CASH");
        Response sale = api.post("/api/v1/sales", token, Map.of(
                "items", List.of(Map.of("variantId", variantId, "quantity", "2")),
                "payments", List.of(Map.of("paymentMethodId", cashId, "amount", "20.00"))),
                storeId, "sale-summary-" + UUID.randomUUID());
        assertThat(sale.status()).as(sale.body().toString()).isEqualTo(201);

        Response preview = api.get("/api/v1/daily-summary/preview", token, storeId);
        assertThat(preview.status()).as(preview.body().toString()).isEqualTo(200);
        assertThat(preview.body().path("messages")).hasSize(3);
        assertThat(preview.body().path("messages").get(0).path("text").asText())
                .contains("Resumo financeiro").contains("Faturamento: R$ 20,00 em 1 venda").contains("Dinheiro R$ 20,00");
        assertThat(preview.body().path("messages").get(2).path("text").asText()).contains("Mais vendidos: Chopp R$ 20,00");

        close(first, "100.00");
        assertThat(summaryLogs()).as("ainda há caixa aberto").isEmpty();
        close(second, "100.00");
        List<JsonNode> logs = summaryLogs();
        assertThat(logs).hasSize(4);
        assertThat(logs).extracting(row -> row.path("destination").asText())
                .containsOnly("5511912345678", "5511988887777");
        assertThat(logs).allSatisfy(row -> assertThat(row.path("status").asText()).isIn("SENT", "FALLBACK", "PENDING"));

        Response reopened = api.post("/api/v1/cash/sessions/" + second + "/reopen", token,
                Map.of("reason", "Conferência"), storeId);
        assertThat(reopened.status()).as(reopened.body().toString()).isEqualTo(200);
        close(second, "100.00");
        assertThat(summaryLogs()).as("o automático não repete no mesmo dia").hasSize(4);

        Response manual = api.post("/api/v1/daily-summary/send", token, Map.of("models", List.of("FINANCIAL")),
                storeId);
        assertThat(manual.status()).as(manual.body().toString()).isEqualTo(200);
        assertThat(manual.body().path("messages").asInt()).isEqualTo(2);
        assertThat(summaryLogs()).hasSize(6);
        Response history = api.get("/api/v1/daily-summary/dispatches", token, storeId);
        assertThat(history.body()).hasSize(6);
        assertThat(history.body().toString()).contains("MANUAL").contains("AUTO");
        Response audit = api.get("/api/v1/audit-logs?action=DAILY_SUMMARY_SENT", token, storeId);
        assertThat(audit.status()).as(audit.body().toString()).isEqualTo(200);
        assertThat(audit.body().path("totalElements").asInt()).isEqualTo(1);
    }

    private List<JsonNode> summaryLogs() {
        Response logs = api.get("/api/v1/whatsapp/logs", token, storeId);
        assertThat(logs.status()).as(logs.body().toString()).isEqualTo(200);
        List<JsonNode> rows = new ArrayList<>();
        logs.body().forEach(row -> {
            if (row.path("templateCode").asText().startsWith("DAILY_")) {
                rows.add(row);
            }
        });
        return rows;
    }

    private UUID openSession(String register, String operator) {
        Response created = api.post("/api/v1/cash/registers", token, Map.of("name", register), storeId);
        assertThat(created.status()).as(created.body().toString()).isEqualTo(201);
        Response opened = api.post("/api/v1/cash/sessions", operator, Map.of(
                "registerId", created.id(), "openingFund", "80.00"), storeId);
        assertThat(opened.status()).as(opened.body().toString()).isEqualTo(201);
        return opened.id();
    }

    private void close(UUID sessionId, String counted) {
        Response closed = api.post("/api/v1/cash/sessions/" + sessionId + "/close", token,
                Map.of("countedCash", counted), storeId);
        assertThat(closed.status()).as(closed.body().toString()).isEqualTo(200);
    }

    private UUID methodId(String kind) {
        for (var node : api.get("/api/v1/payment-methods", token, storeId).body()) {
            if (kind.equals(node.path("kind").asText())) {
                return UUID.fromString(node.path("id").asText());
            }
        }
        throw new AssertionError("Forma " + kind + " não encontrada");
    }
}
