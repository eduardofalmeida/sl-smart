package com.slsmart.catalog;

import static com.slsmart.support.CatalogFixtures.ean13;
import static com.slsmart.support.CatalogFixtures.productBody;
import static com.slsmart.support.CatalogFixtures.simple;
import static com.slsmart.support.CatalogFixtures.variant;
import static org.assertj.core.api.Assertions.assertThat;

import com.fasterxml.jackson.databind.JsonNode;
import com.slsmart.support.CatalogFixtures;
import com.slsmart.support.IntegrationTest;
import com.slsmart.support.TestApi;
import com.slsmart.support.TestApi.Response;
import com.slsmart.support.TestApi.TenantFixture;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;

@IntegrationTest
class CatalogIntegrationTest {

    @Autowired
    private TestApi api;

    private CatalogFixtures catalog;
    private TenantFixture tenant;
    private String token;
    private String suffix;

    @BeforeEach
    void setUp() {
        catalog = new CatalogFixtures(api);
        suffix = UUID.randomUUID().toString().substring(0, 6);
        tenant = api.onboard("Adega " + suffix);
        token = tenant.ownerToken();
    }

    // ---- Categorias -----------------------------------------------------------------------------

    @Test
    void categoriesHaveTwoLevelsUniqueNamesAndGuardedDeletion() {
        UUID drinks = catalog.category(token, "Bebidas", null);
        UUID beers = catalog.category(token, "Cervejas", drinks);
        UUID foods = catalog.category(token, "Porções", null);

        Response grandChild = api.post("/api/v1/catalog/categories", token, Map.of("name", "Long neck", "parentId", beers));
        Response duplicate = api.post("/api/v1/catalog/categories", token, Map.of("name", "cervejas", "parentId", drinks));
        Response sameNameOtherParent = api.post("/api/v1/catalog/categories", token,
                Map.of("name", "Cervejas", "parentId", foods));
        catalog.product(token, simple(beers, "Heineken 600ml", "14.90"));
        Response withProducts = api.delete("/api/v1/catalog/categories/" + beers, token);
        Response withChildren = api.delete("/api/v1/catalog/categories/" + drinks, token);
        UUID empty = catalog.category(token, "Vazia", null);
        Response deleted = api.delete("/api/v1/catalog/categories/" + empty, token);
        Response list = api.get("/api/v1/catalog/categories", token);

        assertThat(fields(grandChild)).containsExactly("parentId");
        assertThat(duplicate.code()).isEqualTo("DUPLICATE_VALUE");
        assertThat(sameNameOtherParent.status()).isEqualTo(201);
        assertThat(withProducts.code()).isEqualTo("BUSINESS_RULE_VIOLATION");
        assertThat(withChildren.code()).isEqualTo("BUSINESS_RULE_VIOLATION");
        assertThat(deleted.status()).isEqualTo(204);
        JsonNode beersRow = find(list.body(), "id", beers.toString());
        assertThat(beersRow.path("productCount").asLong()).isEqualTo(1);
        assertThat(beersRow.path("parentId").asText()).isEqualTo(drinks.toString());
    }

    // ---- Produtos -------------------------------------------------------------------------------

    @Test
    void productWithVariantsBarcodesAndRecipeComputesCostAndMargin() {
        UUID category = catalog.category(token, "Drinks", null);
        Map<String, Object> vodkaBody = simple(category, "Vodka (dose)", "0.00");
        vodkaBody.put("sellable", false);
        vodkaBody.put("unit", "ML");
        vodkaBody.put("trackStock", true);
        ((Map<String, Object>) variants(vodkaBody).get(0)).put("costPrice", "0.08");
        UUID vodkaVariant = variantId(catalog.product(token, vodkaBody).body(), 0);

        String barcode = ean13();
        Map<String, Object> small = variant("300 ml", "CAIP-300", "18.00");
        small.put("barcodes", List.of(barcode));
        small.put("recipe", List.of(Map.of("ingredientVariantId", vodkaVariant, "quantity", "50")));
        Map<String, Object> large = variant("500 ml", "CAIP-500", "25.00");
        large.put("recipe", List.of(Map.of("ingredientVariantId", vodkaVariant, "quantity", "80")));
        Map<String, Object> body = productBody(category, "Caipiroska", List.of(small, large));
        body.put("tags", List.of(" Drinks ", "DRINKS", "gelado"));
        body.put("ncm", "2208.60.00");
        body.put("ageRestricted", true);
        body.put("sendToKitchen", true);
        Response created = catalog.product(token, body);

        JsonNode first = created.body().path("variants").get(0);
        assertThat(first.path("barcodes").get(0).asText()).isEqualTo(barcode);
        assertThat(first.path("recipeCost").decimalValue()).isEqualByComparingTo("4.00");
        assertThat(first.path("marginPercent").decimalValue()).isEqualByComparingTo("77.78");
        assertThat(first.path("recipe").get(0).path("ingredientName").asText()).isEqualTo("Vodka (dose)");
        assertThat(created.body().path("tags")).extracting(JsonNode::asText).containsExactly("drinks", "gelado");
        assertThat(created.text("ncm")).isEqualTo("22086000");

        Map<String, Object> clash = simple(category, "Outro " + suffix, "5.00");
        ((Map<String, Object>) variants(clash).get(0)).put("barcodes", List.of(barcode));
        Map<String, Object> invalid = simple(category, "Inválido " + suffix, "5.00");
        ((Map<String, Object>) variants(invalid).get(0)).put("barcodes", List.of("7891234567890"));
        Map<String, Object> unnamed = productBody(category, "Sem nome " + suffix,
                List.of(variant(null, null, "1.00"), variant(null, null, "2.00")));
        Map<String, Object> duplicateCode = simple(category, "Código " + suffix, "1.00");
        ((Map<String, Object>) variants(duplicateCode).get(0)).put("code", "caip-300");

        assertThat(fields(catalog.createProduct(token, clash))).contains("variants");
        assertThat(fields(catalog.createProduct(token, invalid))).contains("variants[0].barcodes[0]");
        assertThat(fields(catalog.createProduct(token, unnamed))).contains("variants[0].name", "variants[1].name");
        assertThat(fields(catalog.createProduct(token, duplicateCode))).contains("variants[0].code");
        assertThat(catalog.createProduct(token, simple(category, "caipiroska", "1.00")).code()).isEqualTo("DUPLICATE_VALUE");

        Response byBarcode = api.get("/api/v1/catalog/products?search=" + barcode, token);
        Response byCode = api.get("/api/v1/catalog/products?search=caip-5", token);
        Response byTag = api.get("/api/v1/catalog/products?tag=gelado", token);
        assertThat(byBarcode.body().path("content")).hasSize(1);
        assertThat(byCode.body().path("content")).hasSize(1);
        assertThat(byTag.body().path("content").get(0).path("minPrice").decimalValue()).isEqualByComparingTo("18.00");
    }

    @Test
    void updateSwapsIdentifiersRemovesVariantsAndReusesBarcodes() {
        UUID category = catalog.category(token, "Cervejas", null);
        String barcodeA = ean13();
        String barcodeB = ean13();
        Map<String, Object> a = variant("Lata", "CERV-LATA", "6.00");
        a.put("barcodes", List.of(barcodeA));
        Map<String, Object> b = variant("Long neck", "CERV-LN", "8.00");
        b.put("barcodes", List.of(barcodeB));
        Response created = catalog.product(token, productBody(category, "Cerveja Pilsen", List.of(a, b)));
        UUID productId = created.id();
        UUID lataId = variantId(created.body(), 0);
        UUID longNeckId = variantId(created.body(), 1);

        Map<String, Object> swappedA = variant("Long neck", "CERV-LN", "8.50");
        swappedA.put("id", lataId);
        swappedA.put("barcodes", List.of(barcodeB));
        Map<String, Object> swappedB = variant("Lata", "CERV-LATA", "6.50");
        swappedB.put("id", longNeckId);
        swappedB.put("barcodes", List.of(barcodeA));
        Map<String, Object> swap = productBody(category, "Cerveja Pilsen", List.of(swappedA, swappedB));
        swap.put("version", created.body().path("version").asLong());
        Response swapped = api.put("/api/v1/catalog/products/" + productId, token, swap);
        assertThat(swapped.status()).as("troca: %s", swapped.body()).isEqualTo(200);
        assertThat(swapped.body().path("variants").get(0).path("code").asText()).isEqualTo("CERV-LN");
        assertThat(swapped.body().path("variants").get(0).path("barcodes").get(0).asText()).isEqualTo(barcodeB);

        Map<String, Object> keep = variant("Lata", "CERV-LATA", "6.50");
        keep.put("id", longNeckId);
        Map<String, Object> fresh = variant("Garrafa 600", "CERV-LN", "12.00");
        fresh.put("barcodes", List.of(barcodeB));
        Map<String, Object> replace = productBody(category, "Cerveja Pilsen", List.of(keep, fresh));
        replace.put("version", swapped.body().path("version").asLong());
        Response replaced = api.put("/api/v1/catalog/products/" + productId, token, replace);
        assertThat(replaced.status()).as("substituição: %s", replaced.body()).isEqualTo(200);
        assertThat(replaced.body().path("variants")).hasSize(2);
        assertThat(replaced.body().path("variants").get(1).path("barcodes").get(0).asText()).isEqualTo(barcodeB);

        Map<String, Object> stale = productBody(category, "Cerveja Pilsen", List.of(keep));
        stale.put("version", 0L);
        assertThat(api.put("/api/v1/catalog/products/" + productId, token, stale).code())
                .isEqualTo("CONCURRENT_MODIFICATION");
    }

    @Test
    void combosValidateComponentsAndBlockRemovalOfUsedItems() {
        UUID category = catalog.category(token, "Combos", null);
        Response beer = catalog.product(token, simple(category, "Cerveja lata", "6.00"));
        UUID beerVariant = variantId(beer.body(), 0);
        Response ice = catalog.product(token, simple(category, "Gelo 5kg", "15.00"));
        UUID iceVariant = variantId(ice.body(), 0);

        Map<String, Object> combo = simple(category, "Kit churrasco", "40.00");
        combo.put("type", "COMBO");
        combo.put("comboItems", List.of(Map.of("variantId", beerVariant, "quantity", "4"),
                Map.of("variantId", iceVariant, "quantity", "1")));
        Response createdCombo = catalog.product(token, combo);
        assertThat(createdCombo.body().path("comboItems")).hasSize(2);
        assertThat(createdCombo.body().path("comboItems").get(0).path("unitPrice").decimalValue())
                .isEqualByComparingTo("6.00");

        Map<String, Object> nested = simple(category, "Combo de combo", "50.00");
        nested.put("type", "COMBO");
        nested.put("comboItems", List.of(Map.of("variantId", variantId(createdCombo.body(), 0), "quantity", "1")));
        Map<String, Object> tracked = simple(category, "Combo estocado", "50.00");
        tracked.put("type", "COMBO");
        tracked.put("trackStock", true);
        tracked.put("comboItems", List.of(Map.of("variantId", beerVariant, "quantity", "1")));
        Map<String, Object> empty = simple(category, "Combo vazio", "50.00");
        empty.put("type", "COMBO");

        assertThat(fields(catalog.createProduct(token, nested))).contains("comboItems[0].variantId");
        assertThat(fields(catalog.createProduct(token, tracked))).contains("trackStock");
        assertThat(fields(catalog.createProduct(token, empty))).contains("comboItems");

        Response deactivate = api.post("/api/v1/catalog/products/" + beer.id() + "/deactivate", token, Map.of());
        assertThat(deactivate.code()).isEqualTo("BUSINESS_RULE_VIOLATION");

        Map<String, Object> beerWithNewVariant = productBody(category, "Cerveja lata",
                List.of(variant(null, null, "6.00")));
        beerWithNewVariant.put("version", beer.body().path("version").asLong());
        Response removeUsed = api.put("/api/v1/catalog/products/" + beer.id(), token, beerWithNewVariant);
        assertThat(fields(removeUsed)).contains("variants");

        Map<String, Object> changeType = simple(category, "Kit churrasco", "40.00");
        changeType.put("type", "STANDARD");
        changeType.put("version", createdCombo.body().path("version").asLong());
        assertThat(fields(api.put("/api/v1/catalog/products/" + createdCombo.id(), token, changeType))).contains("type");
    }

    @Test
    void recipesCannotBeNestedNorSelfReferencing() {
        UUID category = catalog.category(token, "Cozinha", null);
        Map<String, Object> potatoBody = simple(category, "Batata", "0.00");
        potatoBody.put("sellable", false);
        potatoBody.put("unit", "KG");
        UUID potato = variantId(catalog.product(token, potatoBody).body(), 0);

        Map<String, Object> friesBody = simple(category, "Batata frita", "20.00");
        ((Map<String, Object>) variants(friesBody).get(0))
                .put("recipe", List.of(Map.of("ingredientVariantId", potato, "quantity", "0.3")));
        Response fries = catalog.product(token, friesBody);
        UUID friesVariant = variantId(fries.body(), 0);

        Map<String, Object> nested = simple(category, "Porção mista", "40.00");
        ((Map<String, Object>) variants(nested).get(0))
                .put("recipe", List.of(Map.of("ingredientVariantId", friesVariant, "quantity", "1")));
        assertThat(fields(catalog.createProduct(token, nested))).contains("variants[0].recipe[0].ingredientVariantId");

        Map<String, Object> self = simple(category, "Batata frita", "20.00");
        Map<String, Object> selfVariant = (Map<String, Object>) variants(self).get(0);
        selfVariant.put("id", friesVariant);
        selfVariant.put("recipe", List.of(Map.of("ingredientVariantId", friesVariant, "quantity", "1")));
        self.put("version", fries.body().path("version").asLong());
        assertThat(fields(api.put("/api/v1/catalog/products/" + fries.id(), token, self)))
                .contains("variants[0].recipe[0].ingredientVariantId");

        Map<String, Object> potatoWithRecipe = simple(category, "Batata", "0.00");
        potatoWithRecipe.put("sellable", false);
        potatoWithRecipe.put("unit", "KG");
        Map<String, Object> potatoVariant = (Map<String, Object>) variants(potatoWithRecipe).get(0);
        potatoVariant.put("id", potato);
        UUID oil = variantId(catalog.product(token, insumo(category, "Óleo")).body(), 0);
        potatoVariant.put("recipe", List.of(Map.of("ingredientVariantId", oil, "quantity", "0.1")));
        Response potatoProduct = api.get("/api/v1/catalog/variants?search=Batata&sellable=false", token);
        UUID potatoProductId = UUID.fromString(potatoProduct.body().path("content").get(0).path("productId").asText());
        potatoWithRecipe.put("version", api.get("/api/v1/catalog/products/" + potatoProductId, token)
                .body().path("version").asLong());
        assertThat(fields(api.put("/api/v1/catalog/products/" + potatoProductId, token, potatoWithRecipe)))
                .contains("variants[0].recipe");
    }

    @Test
    void imagesAreProcessedServedPubliclyAndRemoved() {
        UUID category = catalog.category(token, "Vinhos", null);
        UUID productId = catalog.product(token, simple(category, "Vinho tinto", "59.90")).id();

        Response uploaded = api.upload("/api/v1/catalog/products/" + productId + "/images", token, "foto.png",
                CatalogFixtures.png(2400, 1200, false), Map.of());
        assertThat(uploaded.status()).as("upload: %s", uploaded.body()).isEqualTo(200);
        JsonNode image = uploaded.body().get(0);
        assertThat(image.path("width").asInt()).isEqualTo(1600);
        assertThat(image.path("height").asInt()).isEqualTo(800);
        String url = image.path("url").asText();
        assertThat(url).startsWith("/api/v1/public/media/").endsWith("-lg.jpg");

        ResponseEntity<byte[]> large = api.download(url, null, Map.of());
        ResponseEntity<byte[]> small = api.download(image.path("thumbnailUrl").asText(), null, Map.of());
        assertThat(large.getStatusCode().value()).isEqualTo(200);
        assertThat(large.getHeaders().getContentType()).hasToString("image/jpeg");
        assertThat(large.getHeaders().getCacheControl()).contains("immutable");
        assertThat(small.getStatusCode().value()).isEqualTo(200);

        Response transparent = api.upload("/api/v1/catalog/products/" + productId + "/images", token, "logo.png",
                CatalogFixtures.png(300, 300, true), Map.of());
        assertThat(transparent.body().get(1).path("url").asText()).endsWith("-lg.png");

        Response notImage = api.upload("/api/v1/catalog/products/" + productId + "/images", token, "nota.txt",
                "não é imagem".getBytes(), Map.of());
        Response tooSmall = api.upload("/api/v1/catalog/products/" + productId + "/images", token, "mini.png",
                CatalogFixtures.png(20, 20, false), Map.of());
        assertThat(notImage.code()).isEqualTo("UNSUPPORTED_MEDIA_TYPE");
        assertThat(tooSmall.code()).isEqualTo("BUSINESS_RULE_VIOLATION");

        UUID secondId = UUID.fromString(transparent.body().get(1).path("id").asText());
        Response reordered = api.put("/api/v1/catalog/products/" + productId + "/images/order", token,
                Map.of("imageIds", List.of(secondId, UUID.fromString(image.path("id").asText()))));
        assertThat(reordered.body().get(0).path("id").asText()).isEqualTo(secondId.toString());

        Response removed = api.delete("/api/v1/catalog/products/" + productId + "/images/" + image.path("id").asText(),
                token);
        assertThat(removed.body()).hasSize(1);
        assertThat(api.download(url, null, Map.of()).getStatusCode().value()).isEqualTo(404);
        assertThat(api.download("/api/v1/public/media/../../etc/passwd", null, Map.of()).getStatusCode().value())
                .isIn(400, 404);
    }

    // ---- Adicionais -----------------------------------------------------------------------------

    @Test
    void addonGroupsValidateSelectionAndAreLinkedToProducts() {
        Map<String, Object> group = new LinkedHashMap<>();
        group.put("name", "Molhos");
        group.put("minSelect", 0);
        group.put("maxSelect", 2);
        group.put("options", List.of(Map.of("name", "Barbecue", "price", "2.00"),
                Map.of("name", "Cheddar", "price", "3.50")));
        Response created = api.post("/api/v1/catalog/addon-groups", token, group);
        assertThat(created.status()).as("grupo: %s", created.body()).isEqualTo(201);

        Map<String, Object> invalid = new LinkedHashMap<>(group);
        invalid.put("name", "Inválido");
        invalid.put("minSelect", 3);
        invalid.put("options", List.of(Map.of("name", "A", "price", "1.00"), Map.of("name", "a", "price", "1.00")));
        assertThat(fields(api.post("/api/v1/catalog/addon-groups", token, invalid)))
                .contains("minSelect", "options[1].name");

        UUID category = catalog.category(token, "Lanches", null);
        Map<String, Object> burger = simple(category, "Hambúrguer", "30.00");
        burger.put("addonGroupIds", List.of(created.id()));
        Response product = catalog.product(token, burger);
        assertThat(product.body().path("addonGroups").get(0).path("name").asText()).isEqualTo("Molhos");

        Map<String, Object> update = new LinkedHashMap<>(group);
        String keptId = created.body().path("options").get(1).path("id").asText();
        update.put("options", List.of(Map.of("id", keptId, "name", "Cheddar cremoso", "price", "4.00"),
                Map.of("name", "Mostarda", "price", "0.00")));
        update.put("version", created.body().path("version").asLong());
        Response updated = api.put("/api/v1/catalog/addon-groups/" + created.id(), token, update);
        assertThat(updated.status()).as("atualização: %s", updated.body()).isEqualTo(200);
        assertThat(updated.body().path("options").get(0).path("id").asText()).isEqualTo(keptId);
        assertThat(updated.body().path("productCount").asLong()).isEqualTo(1);

        assertThat(api.delete("/api/v1/catalog/addon-groups/" + created.id(), token).code())
                .isEqualTo("BUSINESS_RULE_VIOLATION");
    }

    // ---- Acesso ---------------------------------------------------------------------------------

    @Test
    void catalogRespectsPermissionsAndTenantIsolation() {
        UUID category = catalog.category(token, "Destilados", null);
        UUID productId = catalog.product(token, simple(category, "Gin", "120.00")).id();

        String cashierEmail = TestApi.uniqueEmail("caixa");
        api.createUser(token, cashierEmail, List.of("CASHIER"), List.of(tenant.storeId()));
        String cashier = api.activate(cashierEmail).token();
        assertThat(api.get("/api/v1/catalog/products/" + productId, cashier).status()).isEqualTo(200);
        assertThat(catalog.createProduct(cashier, simple(category, "Rum", "90.00")).code()).isEqualTo("FORBIDDEN");
        assertThat(api.get("/api/v1/catalog/store-prices", cashier, tenant.storeId()).code()).isEqualTo("FORBIDDEN");

        TenantFixture other = api.onboard("Rival " + suffix);
        assertThat(api.get("/api/v1/catalog/products/" + productId, other.ownerToken()).code())
                .isEqualTo("RESOURCE_NOT_FOUND");
        assertThat(fields(catalog.createProduct(other.ownerToken(), simple(category, "Gin", "1.00"))))
                .contains("categoryId");
        assertThat(api.get("/api/v1/catalog/products", other.ownerToken()).body().path("totalElements").asLong())
                .isZero();
        Response foreignVariant = api.get("/api/v1/catalog/variants?search=Gin", other.ownerToken());
        assertThat(foreignVariant.body().path("content")).isEmpty();
    }

    // ---- Preços, promoções e planilha -----------------------------------------------------------

    @Test
    void storePricesAndHappyHourAffectCurrentPrice() {
        UUID category = catalog.category(token, "Happy", null);
        UUID productId = catalog.product(token, simple(category, "Chopp " + suffix, "20.00")).id();
        UUID variantId = variantId(api.get("/api/v1/catalog/products/" + productId, token).body(), 0);

        Response prices = api.get("/api/v1/catalog/store-prices", token, tenant.storeId());
        assertThat(prices.status()).isEqualTo(200);
        Response updated = api.put("/api/v1/catalog/store-prices", token,
                Map.of("prices", List.of(Map.of("variantId", variantId, "salePrice", "18.00")),
                        "availability", List.of(Map.of("productId", productId, "available", true))),
                tenant.storeId());
        assertThat(updated.status()).as("preços: %s", updated.body()).isEqualTo(204);

        Map<String, Object> rule = new LinkedHashMap<>();
        rule.put("name", "Happy hour " + suffix);
        rule.put("discountType", "PERCENT");
        rule.put("discountValue", "10");
        rule.put("daysOfWeek", List.of("FRIDAY"));
        rule.put("startTime", "17:00");
        rule.put("endTime", "20:00");
        rule.put("targets", List.of(Map.of("kind", "PRODUCT", "id", productId)));
        Response createdRule = api.post("/api/v1/catalog/price-rules", token, rule);
        assertThat(createdRule.status()).as("promoção: %s", createdRule.body()).isEqualTo(201);

        // sexta 30/10/2026 17:30 em America/Sao_Paulo = 20:30 UTC
        Response items = api.get("/api/v1/catalog/store-items?search=Chopp&at=2026-10-30T20:30:00Z", token,
                tenant.storeId());
        assertThat(items.body().path("content").get(0).path("storePrice").decimalValue()).isEqualByComparingTo("18.00");
        assertThat(items.body().path("content").get(0).path("price").decimalValue()).isEqualByComparingTo("16.20");
        assertThat(items.body().path("content").get(0).path("promotion").path("name").asText())
                .contains("Happy hour");

        Response outside = api.get("/api/v1/catalog/store-items?search=Chopp&at=2026-10-30T12:00:00Z", token,
                tenant.storeId());
        assertThat(outside.body().path("content").get(0).path("price").decimalValue()).isEqualByComparingTo("18.00");
        JsonNode promotion = outside.body().path("content").get(0).path("promotion");
        assertThat(promotion.isMissingNode() || promotion.isNull()).isTrue();
    }

    @Test
    void csvImportCreatesAndUpdatesProductsAndExportRoundTrips() {
        String barcode = ean13();
        String csv = """
                categoria,subcategoria,nome,unidade,vendavel,preco,codigo,codigos_barras,variacao,ativo
                Destilados,Gin,Gin importado %s,UN,sim,89.90,GIN-%s,%s,,sim
                """.formatted(suffix, suffix, barcode);
        Response imported = api.upload("/api/v1/catalog/import", token, "catalogo.csv",
                csv.getBytes(java.nio.charset.StandardCharsets.UTF_8), Map.of());
        assertThat(imported.status()).as("importação: %s", imported.body()).isEqualTo(200);
        assertThat(imported.body().path("createdProducts").asInt()).isEqualTo(1);

        Response listed = api.get("/api/v1/catalog/products?search=Gin importado", token);
        assertThat(listed.body().path("content").get(0).path("minPrice").decimalValue()).isEqualByComparingTo("89.90");

        String update = """
                categoria,nome,unidade,preco,codigo,ativo
                Destilados,Gin importado %s,UN,79.90,GIN-%s,sim
                """.formatted(suffix, suffix);
        Response updated = api.upload("/api/v1/catalog/import", token, "catalogo.csv",
                update.getBytes(java.nio.charset.StandardCharsets.UTF_8), Map.of());
        assertThat(updated.status()).as("atualização: %s", updated.body()).isEqualTo(200);
        assertThat(updated.body().path("updatedProducts").asInt()).isEqualTo(1);
        Response after = api.get("/api/v1/catalog/products?search=Gin importado", token);
        assertThat(after.body().path("content").get(0).path("minPrice").decimalValue()).isEqualByComparingTo("79.90");

        String invalid = """
                categoria,nome,preco
                Destilados,Gin importado %s,abc
                """.formatted(suffix);
        Response errors = api.upload("/api/v1/catalog/import", token, "catalogo.csv",
                invalid.getBytes(java.nio.charset.StandardCharsets.UTF_8), Map.of());
        assertThat(errors.code()).isEqualTo("VALIDATION_ERROR");
        assertThat(errors.body().path("details").toString()).contains("preco");

        ResponseEntity<byte[]> exported = api.download("/api/v1/catalog/export?format=csv", token, Map.of());
        assertThat(exported.getStatusCode().value()).isEqualTo(200);
        String exportedCsv = new String(exported.getBody(), java.nio.charset.StandardCharsets.UTF_8);
        assertThat(exportedCsv).contains("Gin importado " + suffix);
        assertThat(exportedCsv).contains("79.9");

        ResponseEntity<byte[]> template = api.download("/api/v1/catalog/import/template?format=xlsx", token, Map.of());
        assertThat(template.getStatusCode().value()).isEqualTo(200);
        assertThat(template.getHeaders().getContentDisposition().getFilename()).endsWith(".xlsx");
    }

    // ---- Auxiliares -----------------------------------------------------------------------------

    private static Map<String, Object> insumo(UUID category, String name) {
        Map<String, Object> body = simple(category, name, "0.00");
        body.put("sellable", false);
        return body;
    }

    @SuppressWarnings("unchecked")
    private static List<Object> variants(Map<String, Object> body) {
        return (List<Object>) body.get("variants");
    }

    private static UUID variantId(JsonNode product, int index) {
        return UUID.fromString(product.path("variants").get(index).path("id").asText());
    }

    private static List<String> fields(Response response) {
        assertThat(response.code()).as("esperado erro de validação: %s", response.body()).isEqualTo("VALIDATION_ERROR");
        List<String> fields = new ArrayList<>();
        response.body().path("details").forEach(error -> fields.add(error.path("field").asText()));
        return fields;
    }

    private static JsonNode find(JsonNode array, String field, String value) {
        for (JsonNode node : array) {
            if (value.equals(node.path(field).asText())) {
                return node;
            }
        }
        throw new AssertionError("Não encontrado: " + value);
    }
}
