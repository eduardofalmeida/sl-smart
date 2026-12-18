package com.slsmart.inventory;

import static org.assertj.core.api.Assertions.assertThat;

import com.fasterxml.jackson.databind.JsonNode;
import com.slsmart.support.CatalogFixtures;
import com.slsmart.support.IntegrationTest;
import com.slsmart.support.TestApi;
import com.slsmart.support.TestApi.Response;
import com.slsmart.support.TestApi.TenantFixture;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

/** Fornecedor do produto e reposição (D-127): rascunho por fornecedor preferido e último custo no recebimento. */
@IntegrationTest
class ReplenishmentIntegrationTest {

    @Autowired
    private TestApi api;

    private CatalogFixtures catalog;
    private String token;
    private UUID storeId;
    private UUID categoryId;

    @BeforeEach
    void setUp() {
        catalog = new CatalogFixtures(api);
        TenantFixture tenant = api.onboard("Reposição " + UUID.randomUUID().toString().substring(0, 6));
        token = tenant.ownerToken();
        storeId = tenant.storeId();
        categoryId = catalog.category(token, "Bebidas", null);
    }

    @Test
    void belowMinimumGoesToPreferredSupplierDraftAndReceiptUpdatesLastCost() {
        UUID ambev = supplier("Ambev");
        UUID heineken = supplier("Heineken");
        UUID beer = product("Pilsen lata", "10", "2", "3.50");
        UUID water = product("Água", "5", "1", "1.20");
        UUID wine = product("Vinho", "4", "1", "30.00");
        UUID ice = product("Gelo", "3", "0", "5.00");

        Response links = api.put("/api/v1/stock/variants/" + beer + "/suppliers", token, Map.of("suppliers", List.of(
                link(ambev, true, "AMB-350", "CX", "6", 2), link(heineken, false, null, null, null, null))), storeId);
        assertThat(links.status()).as(links.body().toString()).isEqualTo(200);
        assertThat(links.body().get(0).path("supplierName").asText()).isEqualTo("Ambev");
        assertThat(links.body().get(0).path("preferred").asBoolean()).isTrue();
        // Um fornecedor só já vira o preferido.
        assertThat(api.put("/api/v1/stock/variants/" + water + "/suppliers", token,
                Map.of("suppliers", List.of(link(heineken, null, null, null, null, null))), storeId).status())
                .isEqualTo(200);
        Response twoPreferred = api.put("/api/v1/stock/variants/" + ice + "/suppliers", token, Map.of("suppliers",
                List.of(link(ambev, true, null, null, null, null), link(heineken, true, null, null, null, null))),
                storeId);
        assertThat(twoPreferred.status()).isEqualTo(400);
        // Gelo já está em pedido aberto (de outro fornecedor, sem vínculo).
        UUID other = supplier("Gelo Bom");
        Response open = api.post("/api/v1/purchase-orders", token, Map.of("supplierId", other,
                "items", List.of(Map.of("variantId", ice, "quantity", "6", "unitCost", "4.00"))), storeId);
        assertThat(open.status()).isEqualTo(201);

        // Listas sem busca (picker do pedido e do contas a pagar) não podem quebrar com parâmetro nulo.
        Response activeList = api.get("/api/v1/suppliers?active=true", token, storeId);
        assertThat(activeList.status()).as(activeList.body().toString()).isEqualTo(200);
        assertThat(activeList.body().path("totalElements").asInt()).isEqualTo(3);
        Response options = api.get("/api/v1/finance/supplier-options", token, storeId);
        assertThat(options.status()).as(options.body().toString()).isEqualTo(200);
        assertThat(options.body()).hasSize(3);
        Response searched = api.get("/api/v1/suppliers?search=amb", token, storeId);
        assertThat(searched.body().path("totalElements").asInt()).isEqualTo(1);

        Response suggestions = api.get("/api/v1/insights/replenishment", token, storeId);
        assertThat(suggestions.status()).as(suggestions.body().toString()).isEqualTo(200);
        JsonNode beerRow = row(suggestions.body(), beer);
        assertThat(beerRow.path("supplierName").asText()).isEqualTo("Ambev");
        assertThat(beerRow.path("purchaseUnit").asText()).isEqualTo("CX");
        assertThat(beerRow.path("suggested").decimalValue()).isEqualByComparingTo("18");

        Response drafts = api.post("/api/v1/purchase-orders/replenishment", token, Map.of(), storeId);
        assertThat(drafts.status()).as(drafts.body().toString()).isEqualTo(201);
        Map<String, JsonNode> bySupplier = new HashMap<>();
        drafts.body().path("orders").forEach(order -> bySupplier.put(order.path("supplierName").asText(), order));
        assertThat(bySupplier).containsOnlyKeys("Ambev", "Heineken");
        JsonNode ambevOrder = bySupplier.get("Ambev");
        assertThat(ambevOrder.path("status").asText()).isEqualTo("DRAFT");
        JsonNode beerItem = ambevOrder.path("items").get(0);
        // 18 latas na caixa de 6 → 3 caixas, a 6 × R$ 3,50.
        assertThat(beerItem.path("quantity").decimalValue()).isEqualByComparingTo("3");
        assertThat(beerItem.path("purchaseUnit").asText()).isEqualTo("CX");
        assertThat(beerItem.path("unitCost").decimalValue()).isEqualByComparingTo("21.00");
        assertThat(bySupplier.get("Heineken").path("items").get(0).path("quantity").decimalValue())
                .isEqualByComparingTo("9");
        Map<String, String> reasons = new HashMap<>();
        drafts.body().path("skipped").forEach(item -> reasons.put(item.path("variantId").asText(),
                item.path("reason").asText()));
        assertThat(reasons.get(wine.toString())).isEqualTo("Sem fornecedor preferido.");
        assertThat(reasons.get(ice.toString())).isEqualTo("Já está em um pedido de compra aberto.");

        // Rodar de novo não duplica: tudo já está em pedido aberto.
        Response again = api.post("/api/v1/purchase-orders/replenishment", token, Map.of(), storeId);
        assertThat(again.body().path("orders")).isEmpty();

        // Recebimento: 3 caixas a R$ 24,00 → último custo de R$ 4,00 a lata.
        String itemId = beerItem.path("id").asText();
        Response edited = api.put("/api/v1/purchase-orders/" + ambevOrder.path("id").asText(), token, Map.of(
                "supplierId", ambev, "version", ambevOrder.path("version").asLong(),
                "items", List.of(Map.of("variantId", beer, "quantity", "3", "unitCost", "24.00", "packaged", true))),
                storeId);
        assertThat(edited.status()).as(edited.body().toString()).isEqualTo(200);
        itemId = edited.body().path("items").get(0).path("id").asText();
        Response received = api.post("/api/v1/purchase-orders/" + edited.id() + "/receive", token,
                Map.of("items", List.of(Map.of("itemId", itemId, "quantity", "3"))), storeId);
        assertThat(received.status()).as(received.body().toString()).isEqualTo(200);
        Response beerLinks = api.get("/api/v1/stock/variants/" + beer + "/suppliers", token, storeId);
        assertThat(beerLinks.body().get(0).path("lastCost").decimalValue()).isEqualByComparingTo("4.00");

        // Receber de um fornecedor sem vínculo cria o vínculo, preferido porque o gelo não tinha nenhum.
        UUID iceItem = UUID.fromString(open.body().path("items").get(0).path("id").asText());
        api.post("/api/v1/purchase-orders/" + open.id() + "/receive", token,
                Map.of("items", List.of(Map.of("itemId", iceItem, "quantity", "6"))), storeId);
        Response iceLinks = api.get("/api/v1/stock/variants/" + ice + "/suppliers", token, storeId);
        assertThat(iceLinks.body().get(0).path("supplierName").asText()).isEqualTo("Gelo Bom");
        assertThat(iceLinks.body().get(0).path("preferred").asBoolean()).isTrue();
        assertThat(iceLinks.body().get(0).path("lastCost").decimalValue()).isEqualByComparingTo("4.00");
    }

    // ---- Auxiliares -------------------------------------------------------------------------------

    private UUID supplier(String name) {
        Response created = api.post("/api/v1/suppliers", token, Map.of("name", name));
        assertThat(created.status()).as(created.body().toString()).isEqualTo(201);
        return created.id();
    }

    private UUID product(String name, String minStock, String onHand, String cost) {
        Map<String, Object> variant = CatalogFixtures.variant(null, null, "9.00");
        variant.put("costPrice", cost);
        Map<String, Object> body = CatalogFixtures.productBody(categoryId, name, List.of(variant));
        body.put("trackStock", true);
        body.put("minStock", minStock);
        Response created = catalog.createProduct(token, body);
        assertThat(created.status()).as(created.body().toString()).isEqualTo(201);
        UUID variantId = UUID.fromString(created.body().path("variants").get(0).path("id").asText());
        api.post("/api/v1/stock/movements", token, Map.of("variantId", variantId, "reason", "ADJUSTMENT_IN",
                "quantity", "1"), storeId);
        if (!"1".equals(onHand)) {
            String delta = new java.math.BigDecimal(onHand).subtract(java.math.BigDecimal.ONE).abs().toPlainString();
            String reason = new java.math.BigDecimal(onHand).compareTo(java.math.BigDecimal.ONE) > 0
                    ? "ADJUSTMENT_IN" : "ADJUSTMENT_OUT";
            api.post("/api/v1/stock/movements", token, Map.of("variantId", variantId, "reason", reason,
                    "quantity", delta), storeId);
        }
        return variantId;
    }

    private static Map<String, Object> link(UUID supplierId, Boolean preferred, String code, String unit,
                                            String factor, Integer leadTime) {
        Map<String, Object> link = new LinkedHashMap<>();
        link.put("supplierId", supplierId);
        if (preferred != null) {
            link.put("preferred", preferred);
        }
        if (code != null) {
            link.put("supplierCode", code);
        }
        if (unit != null) {
            link.put("purchaseUnit", unit);
            link.put("purchaseFactor", factor);
        }
        if (leadTime != null) {
            link.put("leadTimeDays", leadTime);
        }
        return link;
    }

    private static JsonNode row(JsonNode rows, UUID variantId) {
        for (JsonNode row : rows) {
            if (variantId.toString().equals(row.path("variantId").asText())) {
                return row;
            }
        }
        throw new AssertionError("Sem sugestão para " + variantId + ": " + rows);
    }
}
