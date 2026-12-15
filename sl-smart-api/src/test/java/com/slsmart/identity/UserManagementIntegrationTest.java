package com.slsmart.identity;

import static org.assertj.core.api.Assertions.assertThat;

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

@IntegrationTest
class UserManagementIntegrationTest {

    @Autowired
    private TestApi api;

    private TenantFixture tenant;
    private UUID secondStore;

    @BeforeEach
    void setUp() {
        tenant = api.onboard("Restaurante Usuarios " + UUID.randomUUID().toString().substring(0, 6));
        secondStore = api.createStore(tenant.ownerToken(), "Filial " + UUID.randomUUID().toString().substring(0, 6));
    }

    @Test
    void ownerCreatesUserWithRolesStoresAndOverrides() {
        String email = TestApi.uniqueEmail("Estoquista");
        Response created = api.post("/api/v1/users", tenant.ownerToken(), api.userRequest(email,
                List.of("STOCK"), List.of(tenant.storeId()), Map.of("REPORTS_VIEW", "GRANT", "INVENTORY_ADJUST", "REVOKE")));

        assertThat(created.status()).isEqualTo(201);
        assertThat(created.headers().getLocation()).hasPath("/api/v1/users/" + created.id());
        assertThat(created.text("email")).as("e-mail normalizado").isEqualTo(email.toLowerCase());
        assertThat(created.body().path("mustChangePassword").asBoolean()).isTrue();
        assertThat(created.body().path("effectivePermissions").toString())
                .contains("INVENTORY_VIEW", "REPORTS_VIEW").doesNotContain("INVENTORY_ADJUST");
        assertThat(created.body().has("passwordHash")).isFalse();

        Response me = api.get("/api/v1/auth/me", api.activate(email).token());
        assertThat(me.body().path("stores").size()).isEqualTo(1);
        assertThat(me.body().path("permissions").toString()).contains("REPORTS_VIEW").doesNotContain("INVENTORY_ADJUST");
    }

    @Test
    void creationIsValidated() {
        Response weakPassword = api.post("/api/v1/users", tenant.ownerToken(), withPassword(
                api.userRequest(TestApi.uniqueEmail("fraca"), List.of("WAITER"), List.of(tenant.storeId()), Map.of()),
                "senha"));
        Response unknownRole = api.post("/api/v1/users", tenant.ownerToken(), api.userRequest(
                TestApi.uniqueEmail("papel"), List.of("CHEF"), List.of(tenant.storeId()), Map.of()));
        Response noStore = api.post("/api/v1/users", tenant.ownerToken(), api.userRequest(
                TestApi.uniqueEmail("semloja"), List.of("WAITER"), List.of(), Map.of()));
        Response foreignStore = api.post("/api/v1/users", tenant.ownerToken(), api.userRequest(
                TestApi.uniqueEmail("outraloja"), List.of("WAITER"), List.of(UUID.randomUUID()), Map.of()));

        assertThat(weakPassword.status()).isEqualTo(400);
        assertThat(unknownRole.status()).isEqualTo(400);
        assertThat(unknownRole.body().path("details").get(0).path("field").asText()).isEqualTo("roles");
        assertThat(noStore.status()).isEqualTo(400);
        assertThat(foreignStore.status()).isIn(400, 404);
    }

    @Test
    void emailMustBeUniqueAcrossThePlatform() {
        TenantFixture other = api.onboard("Outra Empresa " + UUID.randomUUID().toString().substring(0, 6));

        Response duplicate = api.post("/api/v1/users", tenant.ownerToken(), api.userRequest(
                other.ownerEmail().toUpperCase(), List.of("WAITER"), List.of(tenant.storeId()), Map.of()));
        Response adminEmail = api.post("/api/v1/users", tenant.ownerToken(), api.userRequest(
                TestApi.ADMIN_EMAIL, List.of("WAITER"), List.of(tenant.storeId()), Map.of()));

        assertThat(duplicate.status()).isEqualTo(409);
        assertThat(duplicate.code()).isEqualTo("DUPLICATE_VALUE");
        assertThat(adminEmail.code()).isEqualTo("DUPLICATE_VALUE");
    }

    @Test
    void managerCannotEscalatePrivileges() {
        String managerEmail = TestApi.uniqueEmail("gerente");
        api.createUser(tenant.ownerToken(), managerEmail, List.of("MANAGER"), List.of(tenant.storeId()));
        String manager = api.activate(managerEmail).token();

        Response grantOwner = api.post("/api/v1/users", manager, api.userRequest(
                TestApi.uniqueEmail("x"), List.of("OWNER"), List.of(), Map.of()));
        Response grantMissingPermission = api.post("/api/v1/users", manager, api.userRequest(
                TestApi.uniqueEmail("y"), List.of("WAITER"), List.of(tenant.storeId()), Map.of("STORES_MANAGE", "GRANT")));
        Response foreignStore = api.post("/api/v1/users", manager, api.userRequest(
                TestApi.uniqueEmail("z"), List.of("WAITER"), List.of(secondStore), Map.of()));
        Response deactivateOwner = api.post("/api/v1/users/" + tenant.ownerId() + "/deactivate", manager, null);
        Response allowed = api.post("/api/v1/users", manager, api.userRequest(
                TestApi.uniqueEmail("ok"), List.of("CASHIER"), List.of(tenant.storeId()), Map.of()));

        assertThat(grantOwner.status()).isEqualTo(403);
        assertThat(grantMissingPermission.status()).isEqualTo(403);
        assertThat(foreignStore.status()).isEqualTo(403);
        assertThat(deactivateOwner.status()).isEqualTo(403);
        assertThat(allowed.status()).isEqualTo(201);
        Response denied = api.get("/api/v1/audit-logs?action=ACCESS_DENIED", tenant.ownerToken());
        assertThat(denied.body().path("totalElements").asInt()).isGreaterThanOrEqualTo(4);
    }

    @Test
    void usersWithoutPermissionCannotManageUsers() {
        String email = TestApi.uniqueEmail("caixa");
        api.createUser(tenant.ownerToken(), email, List.of("CASHIER"), List.of(tenant.storeId()));
        String cashier = api.activate(email).token();

        assertThat(api.get("/api/v1/users", cashier).status()).isEqualTo(403);
        assertThat(api.get("/api/v1/access/roles", cashier).status()).isEqualTo(403);
        assertThat(api.get("/api/v1/stores", cashier).status()).isEqualTo(403);
        assertThat(api.get("/api/v1/company", cashier).status()).isEqualTo(403);
        assertThat(api.get("/api/v1/platform/tenants", cashier).status()).isEqualTo(403);
    }

    @Test
    void lastActiveOwnerIsProtected() {
        Response selfDeactivation = api.post("/api/v1/users/" + tenant.ownerId() + "/deactivate", tenant.ownerToken(), null);
        Response owner = api.get("/api/v1/users/" + tenant.ownerId(), tenant.ownerToken());
        Response demotion = api.put("/api/v1/users/" + tenant.ownerId(), tenant.ownerToken(), Map.of(
                "fullName", "Proprietário", "roles", List.of("MANAGER"), "storeIds", List.of(tenant.storeId()),
                "permissionOverrides", Map.of(), "version", owner.body().path("version").asLong()));

        assertThat(selfDeactivation.status()).isEqualTo(422);
        assertThat(demotion.status()).isEqualTo(422);

        String secondOwnerEmail = TestApi.uniqueEmail("socio");
        UUID secondOwner = api.createUser(tenant.ownerToken(), secondOwnerEmail, List.of("OWNER"), List.of());
        Response promotedDemotion = api.put("/api/v1/users/" + tenant.ownerId(), tenant.ownerToken(), Map.of(
                "fullName", "Proprietário", "roles", List.of("MANAGER"), "storeIds", List.of(tenant.storeId()),
                "permissionOverrides", Map.of(), "version", owner.body().path("version").asLong()));
        assertThat(promotedDemotion.status()).as("com outro proprietário ativo é permitido").isEqualTo(200);
        assertThat(secondOwner).isNotNull();
    }

    @Test
    void updateRequiresCurrentVersion() {
        UUID id = api.createUser(tenant.ownerToken(), TestApi.uniqueEmail("cozinha"), List.of("KITCHEN"),
                List.of(tenant.storeId()));
        Map<String, Object> update = Map.of("fullName", "Chef", "phone", "11 99999-0000", "roles", List.of("KITCHEN"),
                "storeIds", List.of(tenant.storeId(), secondStore), "permissionOverrides", Map.of(), "version", 0);

        Response first = api.put("/api/v1/users/" + id, tenant.ownerToken(), update);
        Response stale = api.put("/api/v1/users/" + id, tenant.ownerToken(), update);

        assertThat(first.status()).isEqualTo(200);
        assertThat(first.text("fullName")).isEqualTo("Chef");
        assertThat(first.body().path("storeIds").size()).isEqualTo(2);
        assertThat(stale.status()).isEqualTo(409);
        assertThat(stale.code()).isEqualTo("CONCURRENT_MODIFICATION");
    }

    @Test
    void resetPasswordForcesChangeAndEndsSessions() {
        String email = TestApi.uniqueEmail("entregador");
        UUID id = api.createUser(tenant.ownerToken(), email, List.of("DELIVERY"), List.of(tenant.storeId()));
        TestApi.Session session = api.activate(email);

        Response reset = api.post("/api/v1/users/" + id + "/reset-password", tenant.ownerToken(),
                Map.of("newPassword", "Temporaria2026z"));

        assertThat(reset.status()).isEqualTo(200);
        assertThat(reset.body().path("mustChangePassword").asBoolean()).isTrue();
        assertThat(api.refresh(session.refreshCookie()).code()).isEqualTo("SESSION_EXPIRED");
        assertThat(api.loginOk(email, "Temporaria2026z")).isNotNull();
    }

    @Test
    void deactivatedUserCanBeReactivated() {
        String email = TestApi.uniqueEmail("financeiro");
        UUID id = api.createUser(tenant.ownerToken(), email, List.of("FINANCE"), List.of(tenant.storeId()));

        Response deactivated = api.post("/api/v1/users/" + id + "/deactivate", tenant.ownerToken(),
                Map.of("reason", "Férias"));
        Response activated = api.post("/api/v1/users/" + id + "/activate", tenant.ownerToken(), null);

        assertThat(deactivated.text("status")).isEqualTo("INACTIVE");
        assertThat(activated.text("status")).isEqualTo("ACTIVE");
        assertThat(api.login(email, TestApi.PROVISIONAL_PASSWORD).status()).isEqualTo(200);
        Response audit = api.get("/api/v1/audit-logs?action=USER_DEACTIVATED&entityId=" + id, tenant.ownerToken());
        assertThat(audit.body().path("content").get(0).path("reason").asText()).isEqualTo("Férias");
    }

    @Test
    void listFiltersBySearchRoleStoreAndStatus() {
        String email = TestApi.uniqueEmail("filtro");
        UUID id = api.createUser(tenant.ownerToken(), email, List.of("WAITER", "CASHIER"), List.of(secondStore));

        Response bySearch = api.get("/api/v1/users?search=" + email.substring(0, 12), tenant.ownerToken());
        Response byRole = api.get("/api/v1/users?role=WAITER", tenant.ownerToken());
        Response byStore = api.get("/api/v1/users?storeId=" + secondStore + "&sort=email,desc", tenant.ownerToken());
        Response inactive = api.get("/api/v1/users?status=INACTIVE", tenant.ownerToken());

        assertThat(bySearch.body().path("content").get(0).path("id").asText()).isEqualTo(id.toString());
        assertThat(byRole.body().path("totalElements").asInt()).isEqualTo(1);
        assertThat(byStore.body().path("totalElements").asInt()).isEqualTo(1);
        assertThat(inactive.body().path("totalElements").asInt()).isZero();
    }

    @Test
    void accessCatalogListsRolesAndPermissions() {
        Response roles = api.get("/api/v1/access/roles", tenant.ownerToken());
        Response permissions = api.get("/api/v1/access/permissions", tenant.ownerToken());

        assertThat(roles.body().size()).isEqualTo(8);
        assertThat(permissions.body().size()).isEqualTo(21);
        assertThat(roles.body().toString()).contains("OWNER", "MANAGER", "CASHIER", "WAITER", "KITCHEN", "STOCK",
                "FINANCE", "DELIVERY");
        assertThat(permissions.body().toString()).contains("CUSTOMERS_MANAGE", "FINANCE_MANAGE");
    }

    private static Map<String, Object> withPassword(Map<String, Object> request, String password) {
        request.put("password", password);
        return request;
    }
}
