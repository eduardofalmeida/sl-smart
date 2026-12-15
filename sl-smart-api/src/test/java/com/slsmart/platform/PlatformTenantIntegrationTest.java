package com.slsmart.platform;

import static org.assertj.core.api.Assertions.assertThat;

import com.slsmart.shared.tenant.TenantContext;
import com.slsmart.support.Cnpjs;
import com.slsmart.support.IntegrationTest;
import com.slsmart.support.TestApi;
import com.slsmart.support.TestApi.Response;
import com.slsmart.support.TestApi.TenantFixture;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;

@IntegrationTest
class PlatformTenantIntegrationTest {

    @Autowired
    private TestApi api;

    @Autowired
    private JdbcTemplate jdbc;

    @Test
    void onboardingCreatesCompanyStoreAndOwnerAtomically() {
        String ownerEmail = TestApi.uniqueEmail("dono");
        Map<String, Object> request = api.onboardingRequest("Adega Onboarding", ownerEmail);

        Response created = api.post("/api/v1/platform/tenants", api.adminToken(), request);

        assertThat(created.status()).isEqualTo(201);
        UUID tenantId = UUID.fromString(created.body().path("company").path("id").asText());
        assertThat(created.headers().getLocation()).hasPath("/api/v1/platform/tenants/" + tenantId);
        assertThat(created.body().path("company").path("status").asText()).isEqualTo("ACTIVE");
        Response fetched = api.get("/api/v1/platform/tenants/" + tenantId, api.adminToken());
        assertThat(fetched.text("tradeName")).isEqualTo("Adega Onboarding");

        Response firstLogin = api.login(ownerEmail, TestApi.PROVISIONAL_PASSWORD);
        assertThat(firstLogin.body().path("passwordChangeRequired").asBoolean()).isTrue();
    }

    @Test
    void failedOnboardingLeavesNoPartialData() {
        String document = Cnpjs.random();
        String storeName = "Atomica " + UUID.randomUUID().toString().substring(0, 6);
        Map<String, Object> request = withDocument(document);
        request.put("store", TestApi.storeRequest(storeName, null));
        request.put("owner", Map.of("fullName", "Dono", "email", TestApi.ADMIN_EMAIL,
                "password", TestApi.PROVISIONAL_PASSWORD));

        Response failed = api.post("/api/v1/platform/tenants", api.adminToken(), request);

        assertThat(failed.code()).as("e-mail do dono já pertence ao administrador").isEqualTo("DUPLICATE_VALUE");
        assertThat(TenantContext.callAsSystem(() -> jdbc.queryForObject(
                "select count(*) from tenant where document = ?", Long.class, document))).isZero();
        assertThat(TenantContext.callAsSystem(() -> jdbc.queryForObject(
                "select count(*) from store where name = ?", Long.class, storeName))).isZero();
    }

    @Test
    void documentMustBeValidAndUnique() {
        TenantFixture existing = api.onboard("Original " + UUID.randomUUID().toString().substring(0, 6));
        String document = api.get("/api/v1/company", existing.ownerToken()).text("document");

        Map<String, Object> duplicate = withDocument(document);
        Map<String, Object> invalid = withDocument("11.111.111/1111-11");

        assertThat(api.post("/api/v1/platform/tenants", api.adminToken(), duplicate).code()).isEqualTo("DUPLICATE_VALUE");
        Response invalidResponse = api.post("/api/v1/platform/tenants", api.adminToken(), invalid);
        assertThat(invalidResponse.status()).isEqualTo(400);
        assertThat(invalidResponse.body().path("details").get(0).path("field").asText()).isEqualTo("company.document");
    }

    @Test
    void searchListsCompaniesByNameOrDocument() {
        String name = "Busca " + UUID.randomUUID().toString().substring(0, 6);
        TenantFixture fixture = api.onboard(name);
        String document = api.get("/api/v1/company", fixture.ownerToken()).text("document");

        Response all = api.get("/api/v1/platform/tenants", api.adminToken());
        Response byName = api.get("/api/v1/platform/tenants?search=" + name.toLowerCase(), api.adminToken());
        Response byDocument = api.get("/api/v1/platform/tenants?search=" + document, api.adminToken());

        assertThat(all.body().path("totalElements").asInt()).isPositive();
        assertThat(byName.body().path("content").get(0).path("id").asText()).isEqualTo(fixture.tenantId().toString());
        assertThat(byDocument.body().path("totalElements").asInt()).isEqualTo(1);
        assertThat(api.get("/api/v1/platform/tenants/" + UUID.randomUUID(), api.adminToken()).status()).isEqualTo(404);
    }

    @Test
    void onlyPlatformAdminCanManageTenantsAndAdminCannotUseTenantEndpoints() {
        TenantFixture fixture = api.onboard("Restrita " + UUID.randomUUID().toString().substring(0, 6));

        assertThat(api.get("/api/v1/platform/tenants", fixture.ownerToken()).status()).isEqualTo(403);
        assertThat(api.get("/api/v1/platform/tenants", null).status()).isEqualTo(401);
        assertThat(api.get("/api/v1/users", api.adminToken()).status()).isEqualTo(403);
        assertThat(api.get("/api/v1/stores", api.adminToken()).status()).isEqualTo(403);
    }

    private Map<String, Object> withDocument(String document) {
        Map<String, Object> request = new LinkedHashMap<>(api.onboardingRequest("Duplicada", TestApi.uniqueEmail("d")));
        @SuppressWarnings("unchecked")
        Map<String, Object> company = new LinkedHashMap<>((Map<String, Object>) request.get("company"));
        company.put("document", document);
        request.put("company", company);
        return request;
    }
}
