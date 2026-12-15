package com.slsmart.tenant;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.slsmart.shared.tenant.TenantContext;
import com.slsmart.support.IntegrationTest;
import com.slsmart.support.TestApi;
import com.slsmart.support.TestApi.Response;
import com.slsmart.support.TestApi.TenantFixture;
import com.slsmart.support.TestcontainersConfiguration;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataAccessException;
import org.springframework.jdbc.core.JdbcTemplate;

/**
 * Impede o acesso cruzado entre empresas em todas as camadas: API (404 + auditoria), escopo de loja
 * ({@code X-Store-Id}) e banco (Row Level Security com o usuário da aplicação).
 */
@IntegrationTest
class TenantIsolationIntegrationTest {

    @Autowired
    private TestApi api;

    @Autowired
    private JdbcTemplate jdbc;

    private TenantFixture a;
    private TenantFixture b;
    private UUID userOfB;

    @BeforeEach
    void setUp() {
        String suffix = UUID.randomUUID().toString().substring(0, 6);
        a = api.onboard("Empresa A " + suffix);
        b = api.onboard("Empresa B " + suffix);
        userOfB = api.createUser(b.ownerToken(), TestApi.uniqueEmail("b"), List.of("WAITER"), List.of(b.storeId()));
    }

    @Test
    void resourcesOfAnotherTenantAreNotFoundAndAttemptIsAudited() {
        Response store = api.get("/api/v1/stores/" + b.storeId(), a.ownerToken());
        Response user = api.get("/api/v1/users/" + userOfB, a.ownerToken());
        Response update = api.put("/api/v1/stores/" + b.storeId(), a.ownerToken(),
                TestApi.storeRequest("Invasão", 0L));
        Response deactivate = api.post("/api/v1/users/" + userOfB + "/deactivate", a.ownerToken(), null);

        assertThat(List.of(store.status(), user.status(), update.status(), deactivate.status()))
                .containsOnly(404);
        assertThat(store.code()).isEqualTo("RESOURCE_NOT_FOUND");

        Response audit = api.get("/api/v1/audit-logs?action=CROSS_TENANT_ACCESS", a.ownerToken());
        assertThat(audit.body().path("totalElements").asInt()).isEqualTo(4);
        assertThat(audit.body().toString()).contains(b.storeId().toString(), userOfB.toString());
        Response auditOfB = api.get("/api/v1/audit-logs?action=CROSS_TENANT_ACCESS", b.ownerToken());
        assertThat(auditOfB.body().path("totalElements").asInt()).as("B não vê a auditoria de A").isZero();

        Response untouched = api.get("/api/v1/users/" + userOfB, b.ownerToken());
        assertThat(untouched.text("status")).isEqualTo("ACTIVE");
    }

    @Test
    void listingsOnlyContainOwnTenantData() {
        Response stores = api.get("/api/v1/stores", a.ownerToken());
        Response users = api.get("/api/v1/users?size=100", a.ownerToken());
        Response company = api.get("/api/v1/company", a.ownerToken());

        assertThat(stores.body().toString()).contains(a.storeId().toString()).doesNotContain(b.storeId().toString());
        assertThat(users.body().toString()).contains(a.ownerEmail())
                .doesNotContain(b.ownerEmail(), userOfB.toString());
        assertThat(company.text("id")).isEqualTo(a.tenantId().toString());
    }

    @Test
    void userCannotBeLinkedToStoreOfAnotherTenant() {
        Response response = api.post("/api/v1/users", a.ownerToken(), api.userRequest(
                TestApi.uniqueEmail("cruzado"), List.of("WAITER"), List.of(b.storeId()), Map.of()));

        assertThat(response.status()).isIn(400, 404);
    }

    @Test
    void storeHeaderMustReferenceAnAccessibleActiveStore() {
        Response foreign = api.get("/api/v1/auth/me", a.ownerToken(), b.storeId());
        Response own = api.get("/api/v1/auth/me", a.ownerToken(), a.storeId());
        Response malformed = api.call(org.springframework.http.HttpMethod.GET, "/api/v1/auth/me", a.ownerToken(),
                null, Map.of("X-Store-Id", "nao-e-uuid"));

        assertThat(foreign.status()).isEqualTo(403);
        assertThat(foreign.code()).isEqualTo("STORE_ACCESS_DENIED");
        assertThat(own.status()).isEqualTo(200);
        assertThat(malformed.code()).isEqualTo("STORE_ACCESS_DENIED");
        Response audit = api.get("/api/v1/audit-logs?action=STORE_ACCESS_DENIED", a.ownerToken());
        assertThat(audit.body().path("totalElements").asInt()).isEqualTo(2);
    }

    @Test
    void userIsRestrictedToAssignedStores() {
        UUID secondStoreOfA = api.createStore(a.ownerToken(), "Filial A " + UUID.randomUUID().toString().substring(0, 6));
        String email = TestApi.uniqueEmail("caixa");
        api.createUser(a.ownerToken(), email, List.of("CASHIER"), List.of(a.storeId()));
        String cashier = api.activate(email).token();

        assertThat(api.get("/api/v1/auth/me", cashier, a.storeId()).status()).isEqualTo(200);
        assertThat(api.get("/api/v1/auth/me", cashier, secondStoreOfA).code()).isEqualTo("STORE_ACCESS_DENIED");
    }

    @Test
    void rowLevelSecurityHidesOtherTenantsEvenForUnfilteredQueries() {
        long visibleToA = TenantContext.callInTenant(a.tenantId(),
                () -> jdbc.queryForObject("select count(*) from app_user", Long.class));
        long storesOfBVisibleToA = TenantContext.callInTenant(a.tenantId(),
                () -> jdbc.queryForObject("select count(*) from store where tenant_id = ?", Long.class, b.tenantId()));
        long tenantsVisibleToA = TenantContext.callInTenant(a.tenantId(),
                () -> jdbc.queryForObject("select count(*) from tenant", Long.class));
        long withoutTenant = jdbc.queryForObject("select count(*) from app_user", Long.class);

        assertThat(visibleToA).isEqualTo(1);
        assertThat(storesOfBVisibleToA).isZero();
        assertThat(tenantsVisibleToA).isEqualTo(1);
        assertThat(withoutTenant).as("sem tenant definido nada é visível").isZero();
    }

    @Test
    void rowLevelSecurityRejectsWritesIntoAnotherTenant() {
        assertThatThrownBy(() -> TenantContext.callInTenant(a.tenantId(), () -> jdbc.update(
                "insert into store (id, tenant_id, name, slug, type, timezone, active, created_at, updated_at) "
                        + "values (?, ?, 'Intrusa', ?, 'BAR', 'America/Sao_Paulo', true, now(), now())",
                UUID.randomUUID(), b.tenantId(), "intrusa-" + UUID.randomUUID().toString().substring(0, 8))))
                .isInstanceOf(DataAccessException.class)
                .rootCause().hasMessageContaining("row-level security");

        int updated = TenantContext.callInTenant(a.tenantId(),
                () -> jdbc.update("update app_user set full_name = 'x' where id = ?", userOfB));
        assertThat(updated).isZero();
    }

    @Test
    void applicationDatabaseUserHasNoPrivilegeToBypassIsolationOrTamperWithAudit() {
        Map<String, Object> role = jdbc.queryForMap(
                "select rolsuper, rolbypassrls from pg_roles where rolname = current_user");

        assertThat(jdbc.queryForObject("select current_user", String.class))
                .isEqualTo(TestcontainersConfiguration.APP_USER);
        assertThat(role).containsEntry("rolsuper", false).containsEntry("rolbypassrls", false);
        assertThatThrownBy(() -> TenantContext.callAsSystem(
                () -> jdbc.update("update audit_log set reason = 'adulterado'")))
                .isInstanceOf(DataAccessException.class);
        assertThatThrownBy(() -> TenantContext.callAsSystem(
                () -> jdbc.update("delete from audit_log")))
                .isInstanceOf(DataAccessException.class);
        assertThatThrownBy(() -> TenantContext.callAsSystem(
                () -> jdbc.update("insert into role (code, name, description) values ('HACKER', 'x', 'x')")))
                .isInstanceOf(DataAccessException.class);
        assertThatThrownBy(() -> jdbc.queryForObject("select count(*) from flyway_schema_history", Long.class))
                .isInstanceOf(DataAccessException.class);
    }
}
