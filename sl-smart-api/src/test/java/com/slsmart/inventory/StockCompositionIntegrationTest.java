package com.slsmart.inventory;

import static org.assertj.core.api.Assertions.assertThat;

import com.slsmart.support.CatalogFixtures;
import com.slsmart.support.IntegrationTest;
import com.slsmart.support.TestApi;
import com.slsmart.support.TestApi.Response;
import com.slsmart.support.TestApi.TenantFixture;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

/**
 * Estoque por composição (D-126): dose de adega em ml baixando a garrafa em litros, compra em caixa
 * convertida para unidades e hambúrguer com adicional baixando a ficha técnica e o insumo do adicional.
 */
@IntegrationTest
class StockCompositionIntegrationTest {

    @Autowired
    private TestApi api;

    private CatalogFixtures catalog;
    private String token;
    private UUID storeId;
    private UUID categoryId;
    private UUID cashId;

    @BeforeEach
    void setUp() {
        catalog = new CatalogFixtures(api);
        TenantFixture tenant = api.onboard("Composição " + UUID.randomUUID().toString().substring(0, 6));
        token = tenant.ownerToken();
        storeId = tenant.storeId();
        categoryId = catalog.category(token, "Cardápio", null);
        Response register = api.post("/api/v1/cash/registers", token, Map.of("name", "PDV 1"), storeId);
        Response opened = api.post("/api/v1/cash/sessions", token, Map.of(
                "registerId", register.id(), "openingFund", "0.00"), storeId);
        assertThat(opened.status()).as(opened.body().toString()).isEqualTo(201);
        for (var node : api.get("/api/v1/payment-methods", token, storeId).body()) {
            if ("CASH".equals(node.path("kind").asText())) {
                cashId = UUID.fromString(node.path("id").asText());
            }
        }
    }

    @Test
    void adegaDoseInMillilitersDeductsTheBottleInLiters() {
        UUID vodka = ingredient("Vodka", "L");
        purchase(vodka, "2", "40.00");

        Map<String, Object> dose = sellable("Dose de vodka", "15.00",
                List.of(recipe(vodka, "50", "ML")));
        Response created = catalog.createProduct(token, dose);
        assertThat(created.status()).as(created.body().toString()).isEqualTo(201);
        var recipeLine = created.body().path("variants").get(0).path("recipe").get(0);
        assertThat(recipeLine.path("quantity").decimalValue()).isEqualByComparingTo("0.05");
        assertThat(recipeLine.path("inputUnit").asText()).isEqualTo("ML");
        assertThat(recipeLine.path("inputQuantity").decimalValue()).isEqualByComparingTo("50");
        UUID doseVariant = variantOf(created);

        Response sale = sell(doseVariant, "2", List.of(), "30.00", "dose-" + UUID.randomUUID());
        assertThat(sale.status()).as(sale.body().toString()).isEqualTo(201);
        assertThat(sale.body().has("stockWarnings")).isFalse();
        assertThat(qty(vodka)).isEqualByComparingTo("1.900");

        Response invalid = catalog.createProduct(token, sellable("Dose errada", "15.00",
                List.of(recipe(vodka, "50", "G"))));
        assertThat(invalid.status()).isEqualTo(400);
        assertThat(invalid.body().toString()).contains("variants[0].recipe[0].unit").contains("Não é possível converter");
    }

    @Test
    void purchaseInBoxesIsReceivedInUnitsWithUnitCost() {
        Map<String, Object> variant = CatalogFixtures.variant(null, null, "9.00");
        variant.put("purchaseUnit", "CX");
        variant.put("purchaseFactor", "12");
        Map<String, Object> body = CatalogFixtures.productBody(categoryId, "Long neck", List.of(variant));
        body.put("trackStock", true);
        Response product = catalog.createProduct(token, body);
        assertThat(product.status()).as(product.body().toString()).isEqualTo(201);
        assertThat(product.body().path("variants").get(0).path("purchaseUnit").asText()).isEqualTo("CX");
        UUID longNeck = variantOf(product);
        UUID loose = ingredient("Limão", "UN");

        Response supplier = api.post("/api/v1/suppliers", token, Map.of("name", "Distribuidora " + UUID.randomUUID()));
        Map<String, Object> order = new LinkedHashMap<>();
        order.put("supplierId", supplier.id());
        order.put("items", List.of(Map.of("variantId", longNeck, "quantity", "2", "unitCost", "60.00",
                "packaged", true)));
        Response created = api.post("/api/v1/purchase-orders", token, order, storeId);
        assertThat(created.status()).as(created.body().toString()).isEqualTo(201);
        var item = created.body().path("items").get(0);
        assertThat(item.path("purchaseUnit").asText()).isEqualTo("CX");
        assertThat(item.path("purchaseFactor").decimalValue()).isEqualByComparingTo("12");

        Response received = api.post("/api/v1/purchase-orders/" + created.id() + "/receive", token,
                Map.of("items", List.of(Map.of("itemId", item.path("id").asText(), "quantity", "2"))), storeId);
        assertThat(received.status()).as(received.body().toString()).isEqualTo(200);
        assertThat(qty(longNeck)).isEqualByComparingTo("24.000");
        assertThat(balance(longNeck).path("avgCost").decimalValue()).isEqualByComparingTo("5.00");

        Map<String, Object> withoutPackaging = new LinkedHashMap<>();
        withoutPackaging.put("supplierId", supplier.id());
        withoutPackaging.put("items", List.of(Map.of("variantId", loose, "quantity", "1", "unitCost", "1.00",
                "packaged", true)));
        Response rejected = api.post("/api/v1/purchase-orders", token, withoutPackaging, storeId);
        assertThat(rejected.code()).isEqualTo("BUSINESS_RULE_VIOLATION");
    }

    @Test
    void burgerWithExtraBaconDeductsRecipeAndAddonAndFollowsShortagePolicy() {
        UUID beef = ingredient("Carne", "KG");
        UUID bun = ingredient("Pão", "UN");
        UUID bacon = ingredient("Bacon", "KG");
        purchase(beef, "1", "40.00");
        purchase(bun, "3", "1.00");
        purchase(bacon, "0.5", "30.00");

        Map<String, Object> group = new LinkedHashMap<>();
        group.put("name", "Extras");
        group.put("minSelect", 0);
        group.put("maxSelect", 1);
        group.put("options", List.of(Map.of("name", "Bacon extra", "price", "4.00",
                "ingredientVariantId", bacon, "ingredientQuantity", "0.030")));
        Response addonGroup = api.post("/api/v1/catalog/addon-groups", token, group);
        assertThat(addonGroup.status()).as(addonGroup.body().toString()).isEqualTo(201);
        UUID baconOption = UUID.fromString(addonGroup.body().path("options").get(0).path("id").asText());
        assertThat(addonGroup.body().path("options").get(0).path("ingredientVariantId").asText())
                .isEqualTo(bacon.toString());

        Map<String, Object> burger = sellable("X-Burger", "20.00",
                List.of(recipe(beef, "150", "G"), recipe(bun, "1", null)));
        burger.put("addonGroupIds", List.of(addonGroup.id()));
        Response created = catalog.createProduct(token, burger);
        assertThat(created.status()).as(created.body().toString()).isEqualTo(201);
        UUID burgerVariant = variantOf(created);

        Response posItem = api.get("/api/v1/pos/items/" + burgerVariant, token, storeId);
        assertThat(posItem.status()).as(posItem.body().toString()).isEqualTo(200);
        assertThat(posItem.body().path("ingredients").get(0).asText()).isEqualTo("Carne");
        assertThat(posItem.body().path("ingredients").get(1).asText()).isEqualTo("Pão");

        Response sale = sell(burgerVariant, "1", List.of(baconOption), "24.00", "burger-" + UUID.randomUUID());
        assertThat(sale.status()).as(sale.body().toString()).isEqualTo(201);
        assertThat(qty(beef)).isEqualByComparingTo("0.850");
        assertThat(qty(bun)).isEqualByComparingTo("2.000");
        assertThat(qty(bacon)).isEqualByComparingTo("0.470");

        Response cancelled = api.post("/api/v1/sales/" + sale.id() + "/cancel", token,
                Map.of("reason", "pedido errado"), storeId);
        assertThat(cancelled.status()).as(cancelled.body().toString()).isEqualTo(200);
        assertThat(qty(beef)).isEqualByComparingTo("1.000");
        assertThat(qty(bacon)).isEqualByComparingTo("0.500");

        // Padrão WARN: vende quatro com três pães, avisa e deixa o saldo negativo.
        Response settings = api.get("/api/v1/stock/settings", token, storeId);
        assertThat(settings.text("shortagePolicy")).isEqualTo("WARN");
        Response short4 = sell(burgerVariant, "4", List.of(), "80.00", "burger-warn-" + UUID.randomUUID());
        assertThat(short4.status()).as(short4.body().toString()).isEqualTo(201);
        assertThat(short4.body().path("stockWarnings").get(0).asText()).contains("Pão");
        assertThat(qty(bun)).isEqualByComparingTo("-1.000");

        // BLOCK: recusa a venda e não mexe no estoque.
        Response blocked = api.put("/api/v1/stock/settings", token, Map.of("shortagePolicy", "BLOCK"), storeId);
        assertThat(blocked.status()).as(blocked.body().toString()).isEqualTo(200);
        Response refused = sell(burgerVariant, "1", List.of(), "20.00", "burger-block-" + UUID.randomUUID());
        assertThat(refused.code()).isEqualTo("BUSINESS_RULE_VIOLATION");
        assertThat(refused.body().toString()).contains("Estoque insuficiente");
        assertThat(qty(beef)).isEqualByComparingTo("0.400");
    }

    // ---- Auxiliares -------------------------------------------------------------------------------

    private UUID ingredient(String name, String unit) {
        Map<String, Object> body = CatalogFixtures.productBody(categoryId, name + " " + UUID.randomUUID()
                .toString().substring(0, 4), List.of(CatalogFixtures.variant(null, null, "0.00")));
        body.put("name", name);
        body.put("unit", unit);
        body.put("trackStock", true);
        body.put("sellable", false);
        Response created = catalog.createProduct(token, body);
        assertThat(created.status()).as(created.body().toString()).isEqualTo(201);
        return variantOf(created);
    }

    private Map<String, Object> sellable(String name, String price, List<Map<String, Object>> recipe) {
        Map<String, Object> variant = CatalogFixtures.variant(null, null, price);
        variant.put("recipe", recipe);
        return CatalogFixtures.productBody(categoryId, name, List.of(variant));
    }

    private static Map<String, Object> recipe(UUID ingredient, String quantity, String unit) {
        Map<String, Object> line = new LinkedHashMap<>();
        line.put("ingredientVariantId", ingredient);
        line.put("quantity", quantity);
        if (unit != null) {
            line.put("unit", unit);
        }
        return line;
    }

    private void purchase(UUID variantId, String quantity, String unitCost) {
        Response movement = api.post("/api/v1/stock/movements", token, Map.of(
                "variantId", variantId, "reason", "PURCHASE", "quantity", quantity, "unitCost", unitCost), storeId);
        assertThat(movement.status()).as(movement.body().toString()).isEqualTo(201);
    }

    private Response sell(UUID variantId, String quantity, List<UUID> addonIds, String amount, String key) {
        Map<String, Object> item = new LinkedHashMap<>();
        item.put("variantId", variantId);
        item.put("quantity", quantity);
        item.put("addonIds", new ArrayList<>(addonIds));
        return api.post("/api/v1/sales", token, Map.of(
                "items", List.of(item),
                "payments", List.of(Map.of("paymentMethodId", cashId, "amount", amount, "receivedAmount", amount))),
                storeId, key);
    }

    private static UUID variantOf(Response product) {
        return UUID.fromString(product.body().path("variants").get(0).path("id").asText());
    }

    private com.fasterxml.jackson.databind.JsonNode balance(UUID variantId) {
        Response balances = api.get("/api/v1/stock/balances?size=100", token, storeId);
        assertThat(balances.status()).as(balances.body().toString()).isEqualTo(200);
        for (var node : balances.body().path("content")) {
            if (variantId.toString().equals(node.path("variantId").asText())) {
                return node;
            }
        }
        return null;
    }

    private BigDecimal qty(UUID variantId) {
        var node = balance(variantId);
        return node == null ? BigDecimal.ZERO : node.path("quantity").decimalValue();
    }
}
