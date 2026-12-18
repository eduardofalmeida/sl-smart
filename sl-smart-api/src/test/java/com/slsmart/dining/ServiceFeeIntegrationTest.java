package com.slsmart.dining;

import static org.assertj.core.api.Assertions.assertThat;

import com.fasterxml.jackson.databind.JsonNode;
import com.slsmart.support.CatalogFixtures;
import com.slsmart.support.IntegrationTest;
import com.slsmart.support.TestApi;
import com.slsmart.support.TestApi.Response;
import com.slsmart.support.TestApi.TenantFixture;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

/** Aceite da 12.5 (D-124): R$ 100 com R$ 20 isentos geram R$ 8 de serviço, separados na venda, caixa, DRE e relatório. */
@IntegrationTest
class ServiceFeeIntegrationTest {

    @Autowired
    private TestApi api;

    private CatalogFixtures catalog;
    private String token;
    private UUID storeId;

    @BeforeEach
    void setUp() {
        catalog = new CatalogFixtures(api);
        TenantFixture tenant = api.onboard("Bar " + UUID.randomUUID().toString().substring(0, 6));
        token = tenant.ownerToken();
        storeId = tenant.storeId();
    }

    @Test
    void chargesTenPercentOnEligibleItemsAndReportsItApart() {
        Response defaults = api.get("/api/v1/dining/service-fee", token, storeId);
        assertThat(defaults.status()).as(defaults.body().toString()).isEqualTo(200);
        assertThat(defaults.body().path("enabled").asBoolean()).as("adega nasce sem taxa").isFalse();
        Response before = openTab();
        assertThat(before.body().hasNonNull("serviceFeePercent")).isFalse();

        Response invalid = api.put("/api/v1/dining/service-fee", token, Map.of("enabled", true, "percent", "35"),
                storeId);
        assertThat(invalid.status()).isEqualTo(400);
        Response enabled = api.put("/api/v1/dining/service-fee", token, Map.of("enabled", true, "percent", "10"),
                storeId);
        assertThat(enabled.status()).as(enabled.body().toString()).isEqualTo(200);
        assertThat(enabled.body().path("percent").decimalValue()).isEqualByComparingTo("10");

        UUID food = catalog.category(token, "Pratos", null);
        Map<String, Object> exemptCategory = new LinkedHashMap<>();
        exemptCategory.put("name", "Couvert");
        exemptCategory.put("serviceFeeExempt", true);
        Response couvert = api.post("/api/v1/catalog/categories", token, exemptCategory);
        assertThat(couvert.body().path("serviceFeeExempt").asBoolean()).isTrue();
        UUID dish = variant(food, "Moqueca", "80.00");
        UUID cover = variant(couvert.id(), "Couvert artístico", "20.00");

        UUID tabId = openTab().id();
        api.post("/api/v1/tabs/" + tabId + "/items", token, Map.of("variantId", dish, "quantity", "1"), storeId);
        Response tab = api.post("/api/v1/tabs/" + tabId + "/items", token, Map.of("variantId", cover, "quantity", "1"),
                storeId);
        assertThat(tab.status()).as(tab.body().toString()).isEqualTo(200);
        assertThat(tab.body().path("serviceFeePercent").decimalValue()).isEqualByComparingTo("10");
        assertThat(tab.body().path("subtotal").decimalValue()).isEqualByComparingTo("100.00");
        assertThat(tab.body().path("serviceFeeAmount").decimalValue()).isEqualByComparingTo("8.00");
        assertThat(tab.body().path("total").decimalValue()).isEqualByComparingTo("108.00");
        assertThat(tab.body().path("items").get(1).path("serviceFeeExempt").asBoolean()).isTrue();

        Response noReason = api.put("/api/v1/tabs/" + tabId + "/service-fee", token, Map.of("waived", true, "reason", " "),
                storeId);
        assertThat(noReason.status()).isEqualTo(400);
        Response waived = api.put("/api/v1/tabs/" + tabId + "/service-fee", token,
                Map.of("waived", true, "reason", "Cliente reclamou do atendimento"), storeId);
        assertThat(waived.status()).as(waived.body().toString()).isEqualTo(200);
        assertThat(waived.body().path("serviceFeeAmount").decimalValue()).isEqualByComparingTo("0");
        assertThat(waived.body().path("total").decimalValue()).isEqualByComparingTo("100.00");
        Response audit = api.get("/api/v1/audit-logs?action=TAB_SERVICE_FEE_CHANGED", token);
        assertThat(audit.status()).isEqualTo(200);
        JsonNode entry = audit.body().path("content").get(0);
        assertThat(entry.path("reason").asText()).isEqualTo("Cliente reclamou do atendimento");
        assertThat(entry.path("entityId").asText()).isEqualTo(tabId.toString());
        Response restored = api.put("/api/v1/tabs/" + tabId + "/service-fee", token,
                Map.of("waived", false, "reason", "Gerente reconsiderou"), storeId);
        assertThat(restored.body().path("serviceFeeAmount").decimalValue()).isEqualByComparingTo("8.00");

        UUID registerId = api.post("/api/v1/cash/registers", token, Map.of("name", "Caixa"), storeId).id();
        api.post("/api/v1/cash/sessions", token, Map.of("registerId", registerId, "openingFund", "0.00"), storeId);
        UUID cash = methodId("CASH");
        Response closed = api.post("/api/v1/tabs/" + tabId + "/close", token, Map.of(
                "payments", List.of(Map.of("paymentMethodId", cash, "amount", "108.00", "receivedAmount", "110.00"))),
                storeId, "fee-close-" + tabId);
        assertThat(closed.status()).as(closed.body().toString()).isEqualTo(200);
        JsonNode sale = closed.body().path("sale");
        assertThat(sale.path("status").asText()).isEqualTo("COMPLETED");
        assertThat(sale.path("serviceFeeAmount").decimalValue()).isEqualByComparingTo("8.00");
        assertThat(sale.path("surchargeAmount").decimalValue()).isEqualByComparingTo("0");
        assertThat(sale.path("total").decimalValue()).isEqualByComparingTo("108.00");
        String waiter = sale.path("waiterId").asText();
        assertThat(waiter).isEqualTo(closed.body().path("openedBy").asText());

        Response session = api.get("/api/v1/cash/sessions/current", token, storeId);
        assertThat(session.body().path("serviceFeeTotal").decimalValue()).isEqualByComparingTo("8.00");

        String from = Instant.now().minus(1, ChronoUnit.DAYS).toString();
        String to = Instant.now().plus(1, ChronoUnit.DAYS).toString();
        Response dre = api.get("/api/v1/finance/dre?from=" + from + "&to=" + to, token, storeId);
        assertThat(dre.status()).as(dre.body().toString()).isEqualTo(200);
        assertThat(dre.body().path("serviceFees").decimalValue()).isEqualByComparingTo("8.00");
        assertThat(dre.body().path("revenue").decimalValue()).isEqualByComparingTo("108.00");

        Response report = api.get("/api/v1/reports?kind=SERVICE_FEES&from=" + from + "&to=" + to, token, storeId);
        assertThat(report.status()).as(report.body().toString()).isEqualTo(200);
        JsonNode rows = report.body().path("rows");
        assertThat(rows).hasSize(1);
        assertThat(rows.get(0).get(0).asText()).startsWith("Proprietário");
        assertThat(rows.get(0).get(1).asText()).isEqualTo("1");
        assertThat(rows.get(0).get(2).asText()).isEqualTo("100.00");
        assertThat(rows.get(0).get(3).asText()).isEqualTo("8.00");
    }

    private Response openTab() {
        Response opened = api.post("/api/v1/tabs", token, Map.of("type", "STANDALONE"), storeId);
        assertThat(opened.status()).as(opened.body().toString()).isEqualTo(201);
        return opened;
    }

    private UUID variant(UUID category, String name, String price) {
        Response created = catalog.product(token, CatalogFixtures.simple(category, name, price));
        return UUID.fromString(created.body().path("variants").get(0).path("id").asText());
    }

    private UUID methodId(String kind) {
        for (JsonNode node : api.get("/api/v1/payment-methods", token, storeId).body()) {
            if (kind.equals(node.path("kind").asText())) {
                return UUID.fromString(node.path("id").asText());
            }
        }
        throw new AssertionError("Forma " + kind + " não encontrada");
    }
}
