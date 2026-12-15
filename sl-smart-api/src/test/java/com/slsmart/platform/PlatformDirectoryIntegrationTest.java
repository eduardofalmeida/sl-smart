package com.slsmart.platform;

import static org.assertj.core.api.Assertions.assertThat;

import com.fasterxml.jackson.databind.JsonNode;
import com.slsmart.support.IntegrationTest;
import com.slsmart.support.TestApi;
import com.slsmart.support.TestApi.Response;
import com.slsmart.support.TestApi.TenantFixture;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

@IntegrationTest
class PlatformDirectoryIntegrationTest {

    @Autowired
    private TestApi api;

    @Test
    void companyFileShowsUsageStoresUsersAndAdministrativeHistoryOnly() {
        TenantFixture fixture = api.onboardOnTrial("Adega Ficha");
        String base = "/api/v1/platform/tenants/" + fixture.tenantId();

        assertThat(api.get(base + "/stores", fixture.ownerToken()).status()).isEqualTo(403);
        assertThat(api.get(base + "/users", fixture.ownerToken()).status()).isEqualTo(403);
        assertThat(api.get(base + "/usage", fixture.ownerToken()).status()).isEqualTo(403);
        assertThat(api.get(base + "/history", fixture.ownerToken()).status()).isEqualTo(403);
        assertThat(api.get("/api/v1/platform/audit-logs", fixture.ownerToken()).status()).isEqualTo(403);
        assertThat(api.get("/api/v1/platform/admins", fixture.ownerToken()).status()).isEqualTo(403);

        Response stores = api.get(base + "/stores", api.adminToken());
        Response users = api.get(base + "/users", api.adminToken());
        Response usage = api.get(base + "/usage", api.adminToken());
        Response history = api.get(base + "/history?size=50", api.adminToken());

        assertThat(stores.status()).isEqualTo(200);
        assertThat(stores.body()).hasSize(1);
        assertThat(stores.body().get(0).path("name").asText()).isEqualTo("Adega Ficha Centro");
        assertThat(stores.body().get(0).path("type").asText()).isEqualTo("ADEGA");
        assertThat(stores.body().get(0).path("active").asBoolean()).isTrue();
        assertThat(stores.body().get(0).has("document")).isFalse();
        assertThat(stores.body().get(0).has("phone")).isFalse();
        assertThat(stores.body().get(0).has("address")).isFalse();

        assertThat(users.status()).isEqualTo(200);
        assertThat(users.body()).hasSize(1);
        assertThat(users.body().get(0).path("email").asText()).isEqualTo(fixture.ownerEmail());
        assertThat(users.body().get(0).path("roles").get(0).asText()).isEqualTo("OWNER");
        assertThat(users.body().get(0).path("status").asText()).isEqualTo("ACTIVE");
        assertThat(users.body().get(0).has("phone")).isFalse();
        assertThat(users.body().get(0).has("passwordHash")).isFalse();
        assertThat(users.body().get(0).has("permissionOverrides")).isFalse();
        assertThat(users.body().toString()).doesNotContain(TestApi.PROVISIONAL_PASSWORD);

        assertThat(usage.status()).isEqualTo(200);
        assertThat(usage.body().path("activeStores").asInt()).isEqualTo(1);
        assertThat(usage.body().path("maxStores").asInt()).isEqualTo(1);
        assertThat(usage.body().path("activeUsers").asInt()).isEqualTo(1);
        assertThat(usage.body().path("maxUsers").asInt()).isEqualTo(5);
        assertThat(usage.body().path("subscriptionStatus").asText()).isEqualTo("TRIAL");

        assertThat(history.status()).isEqualTo(200);
        assertThat(history.body().path("content").findValuesAsText("action"))
                .contains("TENANT_CREATED", "STORE_CREATED", "USER_CREATED", "SUBSCRIPTION_STARTED")
                .doesNotContain("LOGIN_SUCCEEDED", "PASSWORD_CHANGED", "SALE_COMPLETED");
        assertThat(history.body().path("content").get(0).has("oldValue")).isFalse();
        assertThat(history.body().path("content").get(0).has("newValue")).isFalse();
        assertThat(history.body().path("content").get(0).has("ipAddress")).isFalse();
        assertThat(history.body().toString()).doesNotContain(TestApi.PROVISIONAL_PASSWORD);

        Response company = api.get("/api/v1/company", fixture.ownerToken());
        Map<String, Object> ownerUpdate = new LinkedHashMap<>();
        ownerUpdate.put("legalName", company.text("legalName"));
        ownerUpdate.put("tradeName", "Nome do dono");
        ownerUpdate.put("timezone", company.text("timezone"));
        ownerUpdate.put("version", company.body().path("version").asLong());
        assertThat(api.put("/api/v1/company", fixture.ownerToken(), ownerUpdate).status()).isEqualTo(200);

        Response platformFeed = api.get("/api/v1/platform/audit-logs?size=100", api.adminToken());
        assertThat(platformFeed.status()).isEqualTo(200);
        assertThat(rows(platformFeed, "TENANT_UPDATED", "USER")).isZero();
        assertThat(platformFeed.body().toString()).doesNotContain(TestApi.PROVISIONAL_PASSWORD);
        assertThat(platformFeed.body().path("content").get(0).has("newValue")).isFalse();
        assertThat(platformFeed.body().path("content").get(0).has("ipAddress")).isFalse();

        Response current = api.get(base, api.adminToken());
        Map<String, Object> platformUpdate = new LinkedHashMap<>();
        platformUpdate.put("legalName", "Adega Ficha LTDA");
        platformUpdate.put("tradeName", "Adega Revisada");
        platformUpdate.put("email", "contato@ficha.test");
        platformUpdate.put("timezone", "America/Sao_Paulo");
        platformUpdate.put("version", current.body().path("version").asLong());
        Response updated = api.put(base, api.adminToken(), platformUpdate);
        assertThat(updated.status()).isEqualTo(200);
        assertThat(updated.text("tradeName")).isEqualTo("Adega Revisada");
        assertThat(updated.text("document")).isEqualTo(current.text("document"));
        assertThat(api.put(base, fixture.ownerToken(), platformUpdate).status()).isEqualTo(403);

        Response after = api.get("/api/v1/platform/audit-logs?size=100", api.adminToken());
        assertThat(rows(after, "TENANT_UPDATED", "PLATFORM_ADMIN")).isPositive();
        Response companyHistory = api.get(base + "/history?size=50", api.adminToken());
        assertThat(companyHistory.body().path("content").findValuesAsText("action")).contains("TENANT_UPDATED");

        assertThat(api.get("/api/v1/platform/tenants/" + UUID.randomUUID() + "/stores", api.adminToken()).status())
                .isEqualTo(404);
    }

    @Test
    void platformAdminCanBeCreatedAndDeactivatedWithoutRemovingTheLastOne() {
        String email = TestApi.uniqueEmail("admin-plataforma");
        Map<String, Object> request = new LinkedHashMap<>();
        request.put("fullName", "Segunda Admin");
        request.put("email", email);
        request.put("password", "Plataforma2026x");

        Response duplicate = api.post("/api/v1/platform/admins", api.adminToken(),
                Map.of("fullName", "Outra", "email", TestApi.ADMIN_EMAIL, "password", "Plataforma2026x"));
        assertThat(duplicate.status()).isEqualTo(409);

        Response created = api.post("/api/v1/platform/admins", api.adminToken(), request);
        assertThat(created.status()).isEqualTo(201);
        assertThat(created.body().has("passwordHash")).isFalse();
        assertThat(created.body().path("mustChangePassword").asBoolean()).isTrue();
        assertThat(created.body().path("active").asBoolean()).isTrue();
        assertThat(created.body().toString()).doesNotContain("Plataforma2026x");
        UUID createdId = created.id();

        Response login = api.login(email, "Plataforma2026x");
        assertThat(login.status()).isEqualTo(200);

        Response list = api.get("/api/v1/platform/admins", api.adminToken());
        assertThat(list.status()).isEqualTo(200);
        assertThat(list.body().toString()).doesNotContain("passwordHash");
        JsonNode self = null;
        for (JsonNode row : list.body()) {
            if (TestApi.ADMIN_EMAIL.equals(row.path("email").asText())) {
                self = row;
            }
        }
        assertThat(self).isNotNull();
        Response own = api.post("/api/v1/platform/admins/" + self.path("id").asText() + "/deactivate",
                api.adminToken(), Map.of());
        assertThat(own.status()).isEqualTo(422);
        assertThat(own.code()).isEqualTo("BUSINESS_RULE_VIOLATION");

        Response deactivated = api.post("/api/v1/platform/admins/" + createdId + "/deactivate", api.adminToken(),
                Map.of());
        assertThat(deactivated.status()).isEqualTo(200);
        assertThat(deactivated.body().path("active").asBoolean()).isFalse();
        assertThat(api.login(email, "Plataforma2026x").status()).isEqualTo(401);

        Response reactivated = api.post("/api/v1/platform/admins/" + createdId + "/activate", api.adminToken(),
                Map.of());
        assertThat(reactivated.status()).isEqualTo(200);
        assertThat(reactivated.body().path("active").asBoolean()).isTrue();
        assertThat(api.login(email, "Plataforma2026x").status()).isEqualTo(200);

        Response audit = api.get("/api/v1/platform/audit-logs?size=100", api.adminToken());
        assertThat(audit.body().path("content").findValuesAsText("action"))
                .contains("PLATFORM_ADMIN_CREATED", "PLATFORM_ADMIN_DEACTIVATED", "PLATFORM_ADMIN_ACTIVATED");
        assertThat(audit.body().toString()).doesNotContain("Plataforma2026x");
    }

    private static int rows(Response page, String action, String actorType) {
        int count = 0;
        for (JsonNode row : page.body().path("content")) {
            if (action.equals(row.path("action").asText()) && actorType.equals(row.path("actorType").asText())) {
                count++;
            }
        }
        return count;
    }
}
