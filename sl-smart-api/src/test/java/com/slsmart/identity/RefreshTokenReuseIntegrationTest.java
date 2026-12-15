package com.slsmart.identity;

import static org.assertj.core.api.Assertions.assertThat;

import com.slsmart.support.IntegrationTest;
import com.slsmart.support.TestApi;
import com.slsmart.support.TestApi.Response;
import com.slsmart.support.TestApi.Session;
import com.slsmart.support.TestApi.TenantFixture;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.context.TestPropertySource;

/** Sem janela de tolerância, qualquer reapresentação de um refresh token já rotacionado é tratada como roubo. */
@IntegrationTest
@TestPropertySource(properties = "slsmart.security.refresh-token.reuse-grace-period=0s")
class RefreshTokenReuseIntegrationTest {

    @Autowired
    private TestApi api;

    @Test
    void reusingRotatedTokenRevokesWholeFamilyAndIsAudited() {
        TenantFixture tenant = api.onboard("Bar Reuso");
        Session session = api.loginOk(tenant.ownerEmail(), TestApi.USER_PASSWORD);
        Response rotated = api.refresh(session.refreshCookie());
        assertThat(rotated.status()).isEqualTo(200);

        Response reuse = api.refresh(session.refreshCookie());

        assertThat(reuse.status()).isEqualTo(401);
        assertThat(reuse.code()).isEqualTo("SESSION_EXPIRED");
        assertThat(api.refresh(rotated.refreshCookie()).code())
                .as("o token legítimo mais recente também é revogado").isEqualTo("SESSION_EXPIRED");
        Response audit = api.get("/api/v1/audit-logs?action=REFRESH_TOKEN_REUSE", tenant.ownerToken());
        assertThat(audit.body().path("content").size()).isEqualTo(1);
    }
}
