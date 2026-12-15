package com.slsmart.tenant;

import static org.assertj.core.api.Assertions.assertThat;

import com.slsmart.support.IntegrationTest;
import com.slsmart.support.TestApi;
import com.slsmart.support.TestApi.Response;
import com.slsmart.support.TestApi.TenantFixture;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

@IntegrationTest
class StoreAndCompanyIntegrationTest {

    @Autowired
    private TestApi api;

    private TenantFixture tenant;
    private String suffix;

    @BeforeEach
    void setUp() {
        suffix = UUID.randomUUID().toString().substring(0, 6);
        tenant = api.onboard("Pizzaria " + suffix);
    }

    @Test
    void storeIsCreatedWithGeneratedSlugAndNormalizedFields() {
        Map<String, Object> request = new LinkedHashMap<>(TestApi.storeRequest("Pizzaria São João " + suffix, null));
        request.put("type", "PIZZARIA");
        request.put("primaryColor", "#AABBCC");
        request.put("address", Map.of("city", "São Paulo", "state", "SP", "zipCode", "01310-100"));

        Response created = api.post("/api/v1/stores", tenant.ownerToken(), request);

        assertThat(created.status()).isEqualTo(201);
        assertThat(created.text("slug")).isEqualTo("pizzaria-sao-joao-" + suffix);
        assertThat(created.text("primaryColor")).isEqualTo("#aabbcc");
        assertThat(created.text("timezone")).isEqualTo("America/Sao_Paulo");
        assertThat(created.body().path("address").path("zipCode").asText()).isEqualTo("01310100");
        assertThat(created.body().path("active").asBoolean()).isTrue();
    }

    @Test
    void storeNamesAndSlugsMustBeUnique() {
        String name = "Unidade " + suffix;
        api.createStore(tenant.ownerToken(), name);
        Response sameName = api.post("/api/v1/stores", tenant.ownerToken(), TestApi.storeRequest(name.toUpperCase(), null));

        Map<String, Object> explicitSlug = new LinkedHashMap<>(TestApi.storeRequest("Outra " + suffix, null));
        explicitSlug.put("slug", "unidade-" + suffix);
        Response sameSlug = api.post("/api/v1/stores", tenant.ownerToken(), explicitSlug);

        TenantFixture other = api.onboard("Concorrente " + suffix);
        Response sameNameElsewhere = api.post("/api/v1/stores", other.ownerToken(), TestApi.storeRequest(name, null));

        assertThat(sameName.code()).isEqualTo("DUPLICATE_VALUE");
        assertThat(sameSlug.code()).isEqualTo("DUPLICATE_VALUE");
        assertThat(sameNameElsewhere.status()).as("nome é único por empresa").isEqualTo(201);
        assertThat(sameNameElsewhere.text("slug")).as("slug é global: recebe sufixo").isNotEqualTo("unidade-" + suffix);
    }

    @Test
    void storeUpdateUsesOptimisticVersion() {
        UUID id = api.createStore(tenant.ownerToken(), "Bar " + suffix);

        Response updated = api.put("/api/v1/stores/" + id, tenant.ownerToken(), TestApi.storeRequest("Bar Novo " + suffix, 0L));
        Response stale = api.put("/api/v1/stores/" + id, tenant.ownerToken(), TestApi.storeRequest("Bar Velho " + suffix, 0L));
        Response missingVersion = api.put("/api/v1/stores/" + id, tenant.ownerToken(), TestApi.storeRequest("Bar " + suffix, null));

        assertThat(updated.status()).isEqualTo(200);
        assertThat(updated.text("name")).isEqualTo("Bar Novo " + suffix);
        assertThat(stale.code()).isEqualTo("CONCURRENT_MODIFICATION");
        assertThat(missingVersion.code()).isEqualTo("VALIDATION_ERROR");
    }

    @Test
    void lastActiveStoreCannotBeDeactivatedAndInactiveStoresLeaveTheSession() {
        Response lastStore = api.post("/api/v1/stores/" + tenant.storeId() + "/deactivate", tenant.ownerToken(), null);
        assertThat(lastStore.status()).isEqualTo(422);

        UUID second = api.createStore(tenant.ownerToken(), "Quiosque " + suffix);
        Response deactivated = api.post("/api/v1/stores/" + second + "/deactivate", tenant.ownerToken(),
                Map.of("reason", "Reforma"));
        assertThat(deactivated.body().path("active").asBoolean()).isFalse();
        assertThat(api.get("/api/v1/auth/me", tenant.ownerToken(), second).code()).isEqualTo("STORE_ACCESS_DENIED");

        Response me = api.get("/api/v1/auth/me", api.loginOk(tenant.ownerEmail(), TestApi.USER_PASSWORD).token());
        assertThat(me.body().path("stores").toString()).doesNotContain(second.toString());

        Response activated = api.post("/api/v1/stores/" + second + "/activate", tenant.ownerToken(), null);
        assertThat(activated.body().path("active").asBoolean()).isTrue();
        assertThat(api.get("/api/v1/stores/" + second, tenant.ownerToken()).status()).isEqualTo(200);
    }

    @Test
    void companyProfileCanBeReadAndUpdatedButNotItsDocument() {
        Response company = api.get("/api/v1/company", tenant.ownerToken());
        Map<String, Object> update = new LinkedHashMap<>();
        update.put("legalName", "Pizzaria Nova LTDA");
        update.put("tradeName", "Pizzaria Nova " + suffix);
        update.put("email", "contato@pizzaria.test");
        update.put("timezone", "America/Manaus");
        update.put("version", company.body().path("version").asLong());

        Response updated = api.put("/api/v1/company", tenant.ownerToken(), update);
        Response stale = api.put("/api/v1/company", tenant.ownerToken(), update);
        update.put("timezone", "Marte/Olympus");
        Response invalidZone = api.put("/api/v1/company", tenant.ownerToken(), update);

        assertThat(updated.status()).isEqualTo(200);
        assertThat(updated.text("tradeName")).isEqualTo("Pizzaria Nova " + suffix);
        assertThat(updated.text("document")).isEqualTo(company.text("document"));
        assertThat(updated.text("currency")).isEqualTo("BRL");
        assertThat(stale.code()).isEqualTo("CONCURRENT_MODIFICATION");
        assertThat(invalidZone.status()).isEqualTo(400);
        Response audit = api.get("/api/v1/audit-logs?action=TENANT_UPDATED", tenant.ownerToken());
        assertThat(audit.body().path("content").get(0).path("newValue").path("tradeName").asText())
                .isEqualTo("Pizzaria Nova " + suffix);
    }

    @Test
    void managerWithoutStoresPermissionCannotManageStores() {
        String email = TestApi.uniqueEmail("gerente");
        api.createUser(tenant.ownerToken(), email, List.of("MANAGER"), List.of(tenant.storeId()));
        String manager = api.activate(email).token();

        assertThat(api.post("/api/v1/stores", manager, TestApi.storeRequest("Proibida", null)).status()).isEqualTo(403);
        assertThat(api.get("/api/v1/company", manager).status()).isEqualTo(403);
        assertThat(api.get("/api/v1/audit-logs", manager).status()).isEqualTo(200);
    }

    @Test
    void storeLogoIsProcessedServedAndRemoved() {
        Response uploaded = api.upload("/api/v1/stores/" + tenant.storeId() + "/logo", tenant.ownerToken(),
                "logo.png", com.slsmart.support.CatalogFixtures.png(400, 400, true), Map.of());
        assertThat(uploaded.status()).as("logo: %s", uploaded.body()).isEqualTo(200);
        String url = uploaded.body().path("logoUrl").asText();
        assertThat(url).startsWith("/api/v1/public/media/").endsWith("-lg.png");
        assertThat(api.download(url, null, Map.of()).getStatusCode().value()).isEqualTo(200);

        Response removed = api.delete("/api/v1/stores/" + tenant.storeId() + "/logo", tenant.ownerToken());
        assertThat(removed.status()).isEqualTo(200);
        assertThat(removed.body().path("logoUrl").asText(null)).isNull();
        assertThat(api.download(url, null, Map.of()).getStatusCode().value()).isEqualTo(404);
    }
}
