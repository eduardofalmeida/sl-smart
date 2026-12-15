package com.slsmart.identity;

import static org.assertj.core.api.Assertions.assertThat;

import com.slsmart.support.IntegrationTest;
import com.slsmart.support.TestApi;
import com.slsmart.support.TestApi.Response;
import com.slsmart.support.TestApi.Session;
import com.slsmart.support.TestApi.TenantFixture;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

@IntegrationTest
class AuthenticationIntegrationTest {

    @Autowired
    private TestApi api;

    private TenantFixture tenant;

    @BeforeEach
    void setUp() {
        tenant = api.onboard("Adega Auth " + UUID.randomUUID().toString().substring(0, 6));
    }

    @Test
    void loginIssuesShortLivedTokenAndHardenedRefreshCookie() {
        Response login = api.login(tenant.ownerEmail(), TestApi.USER_PASSWORD);

        assertThat(login.status()).isEqualTo(200);
        assertThat(login.text("tokenType")).isEqualTo("Bearer");
        assertThat(login.body().path("expiresIn").asLong()).isEqualTo(900);
        assertThat(login.body().path("passwordChangeRequired").asBoolean()).isFalse();
        assertThat(login.headers().getCacheControl()).isEqualTo("no-store");
        assertThat(login.rawSetCookie())
                .contains("HttpOnly", "Secure", "SameSite=Strict", "Path=/api/v1/auth", "Max-Age=");
        assertThat(login.body().toString()).doesNotContain(login.refreshCookie());
    }

    @Test
    void meReturnsProfileTenantAndAllActiveStoresForOwner() {
        Response me = api.get("/api/v1/auth/me", tenant.ownerToken());

        assertThat(me.status()).isEqualTo(200);
        assertThat(me.text("email")).isEqualTo(tenant.ownerEmail());
        assertThat(me.text("type")).isEqualTo("USER");
        assertThat(me.body().path("tenant").path("id").asText()).isEqualTo(tenant.tenantId().toString());
        assertThat(me.body().path("roles").toString()).contains("OWNER");
        assertThat(me.body().path("permissions").toString()).contains("USERS_MANAGE", "STORES_MANAGE", "AUDIT_VIEW");
        assertThat(me.body().path("stores").get(0).path("id").asText()).isEqualTo(tenant.storeId().toString());
    }

    @Test
    void wrongPasswordAndUnknownEmailFailIdentically() {
        Response wrongPassword = api.login(tenant.ownerEmail(), "SenhaErrada2026");
        Response unknownEmail = api.login(TestApi.uniqueEmail("ninguem"), "SenhaErrada2026");

        assertThat(wrongPassword.status()).isEqualTo(401);
        assertThat(unknownEmail.status()).isEqualTo(401);
        assertThat(wrongPassword.code()).isEqualTo("INVALID_CREDENTIALS");
        assertThat(unknownEmail.code()).isEqualTo("INVALID_CREDENTIALS");
        assertThat(wrongPassword.text("detail")).isEqualTo(unknownEmail.text("detail"));
    }

    @Test
    void emailIsCaseInsensitiveOnLogin() {
        assertThat(api.login(tenant.ownerEmail().toUpperCase(), TestApi.USER_PASSWORD).status()).isEqualTo(200);
    }

    @Test
    void accountIsLockedAfterFiveFailuresAndLockIsAudited() {
        String email = TestApi.uniqueEmail("caixa");
        api.createUser(tenant.ownerToken(), email, List.of("CASHIER"), List.of(tenant.storeId()));

        for (int i = 0; i < 5; i++) {
            assertThat(api.login(email, "SenhaErrada2026").status()).isEqualTo(401);
        }
        Response correctButLocked = api.login(email, TestApi.PROVISIONAL_PASSWORD);

        assertThat(correctButLocked.status()).isEqualTo(401);
        assertThat(correctButLocked.code()).isEqualTo("INVALID_CREDENTIALS");
        Response audit = api.get("/api/v1/audit-logs?action=ACCOUNT_LOCKED", tenant.ownerToken());
        assertThat(audit.body().path("content").toString()).contains(email);
        Response users = api.get("/api/v1/users?search=" + email, tenant.ownerToken());
        assertThat(users.body().path("content").get(0).path("locked").asBoolean()).isTrue();
    }

    @Test
    void provisionalPasswordBlocksEverythingExceptProfileAndPasswordChange() {
        String email = TestApi.uniqueEmail("gerente");
        api.createUser(tenant.ownerToken(), email, List.of("MANAGER"), List.of(tenant.storeId()));
        Session provisional = api.loginOk(email, TestApi.PROVISIONAL_PASSWORD);

        Response blocked = api.get("/api/v1/users", provisional.token());
        Response me = api.get("/api/v1/auth/me", provisional.token());

        assertThat(blocked.status()).isEqualTo(403);
        assertThat(blocked.code()).isEqualTo("PASSWORD_CHANGE_REQUIRED");
        assertThat(me.status()).isEqualTo(200);
        assertThat(me.body().path("passwordChangeRequired").asBoolean()).isTrue();

        Response changed = api.changePassword(provisional.token(), TestApi.PROVISIONAL_PASSWORD, TestApi.USER_PASSWORD);
        assertThat(changed.status()).isEqualTo(200);
        assertThat(changed.body().path("passwordChangeRequired").asBoolean()).isFalse();
        assertThat(api.get("/api/v1/users", changed.text("accessToken")).status()).isEqualTo(200);
        assertThat(api.refresh(provisional.refreshCookie()).code())
                .as("sessões anteriores são encerradas").isEqualTo("SESSION_EXPIRED");
    }

    @Test
    void passwordChangeValidatesCurrentPasswordAndPolicy() {
        Response wrongCurrent = api.changePassword(tenant.ownerToken(), "NaoEhAtual2026", "OutraSenha2026");
        Response weak = api.changePassword(tenant.ownerToken(), TestApi.USER_PASSWORD, "curta1");
        Response same = api.changePassword(tenant.ownerToken(), TestApi.USER_PASSWORD, TestApi.USER_PASSWORD);

        assertThat(wrongCurrent.status()).isEqualTo(422);
        assertThat(weak.status()).isEqualTo(400);
        assertThat(weak.body().path("details").get(0).path("field").asText()).isEqualTo("newPassword");
        assertThat(same.status()).isEqualTo(422);
    }

    @Test
    void refreshRotatesTokenAndConcurrentReuseWithinGraceIsSignaled() {
        Session session = api.loginOk(tenant.ownerEmail(), TestApi.USER_PASSWORD);

        Response first = api.refresh(session.refreshCookie());
        Response replay = api.refresh(session.refreshCookie());

        assertThat(first.status()).isEqualTo(200);
        assertThat(first.refreshCookie()).isNotBlank().isNotEqualTo(session.refreshCookie());
        assertThat(api.get("/api/v1/auth/me", first.text("accessToken")).status()).isEqualTo(200);
        assertThat(replay.status()).isEqualTo(409);
        assertThat(replay.code()).isEqualTo("REFRESH_TOKEN_ROTATED");
        assertThat(api.refresh(first.refreshCookie()).status()).as("família continua válida").isEqualTo(200);
    }

    @Test
    void refreshWithoutOrWithUnknownCookieExpiresSession() {
        assertThat(api.refresh(null).code()).isEqualTo("SESSION_EXPIRED");
        assertThat(api.refresh("token-inexistente").code()).isEqualTo("SESSION_EXPIRED");
    }

    @Test
    void logoutRevokesSessionAndClearsCookie() {
        Session session = api.loginOk(tenant.ownerEmail(), TestApi.USER_PASSWORD);

        Response logout = api.logout(session.refreshCookie());

        assertThat(logout.status()).isEqualTo(204);
        assertThat(logout.rawSetCookie()).contains("Max-Age=0");
        assertThat(api.refresh(session.refreshCookie()).code()).isEqualTo("SESSION_EXPIRED");
        assertThat(api.logout(session.refreshCookie()).status()).as("idempotente").isEqualTo(204);
    }

    @Test
    void deactivatedUserCannotLoginNorRenewSession() {
        String email = TestApi.uniqueEmail("garcom");
        UUID id = api.createUser(tenant.ownerToken(), email, List.of("WAITER"), List.of(tenant.storeId()));
        Session session = api.activate(email);

        Response deactivated = api.post("/api/v1/users/" + id + "/deactivate", tenant.ownerToken(),
                Map.of("reason", "Desligado"));

        assertThat(deactivated.status()).isEqualTo(200);
        assertThat(api.refresh(session.refreshCookie()).code()).isEqualTo("SESSION_EXPIRED");
        assertThat(api.login(email, TestApi.USER_PASSWORD).code()).isEqualTo("INVALID_CREDENTIALS");
    }

    @Test
    void platformAdminProfileHasNoTenant() {
        Response me = api.get("/api/v1/auth/me", api.adminToken());

        assertThat(me.status()).isEqualTo(200);
        assertThat(me.text("type")).isEqualTo("PLATFORM_ADMIN");
        assertThat(me.body().path("tenant").isMissingNode()).isTrue();
        assertThat(me.body().path("roles").toString()).contains("PLATFORM_ADMIN");
    }

    @Test
    void loginAttemptsAreAudited() {
        api.login(tenant.ownerEmail(), "SenhaErrada2026");

        Response audit = api.get("/api/v1/audit-logs?action=LOGIN_FAILED&actorId=" + tenant.ownerId(),
                tenant.ownerToken());

        assertThat(audit.status()).isEqualTo(200);
        assertThat(audit.body().path("content").get(0).path("reason").asText()).isEqualTo("INVALID_PASSWORD");
    }
}
