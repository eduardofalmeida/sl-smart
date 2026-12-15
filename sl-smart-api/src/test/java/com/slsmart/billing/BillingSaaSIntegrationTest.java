package com.slsmart.billing;

import static org.assertj.core.api.Assertions.assertThat;

import com.slsmart.support.IntegrationTest;
import com.slsmart.support.TestApi;
import com.slsmart.support.TestApi.Response;
import com.slsmart.support.TestApi.TenantFixture;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

@IntegrationTest
class BillingSaaSIntegrationTest {

    @Autowired
    private TestApi api;

    @Test
    void trialBasicCapsStoresThenUpgradePaymentAndDelinquency() {
        TenantFixture tenant = api.onboardOnTrial("Adega SaaS " + UUID.randomUUID().toString().substring(0, 6));

        Response plans = api.get("/api/v1/platform/plans", api.adminToken());
        assertThat(plans.status()).isEqualTo(200);
        assertThat(plans.body().toString()).contains("BASIC", "ENTERPRISE");

        Response listed = api.get("/api/v1/platform/subscriptions", api.adminToken());
        assertThat(listed.status()).isEqualTo(200);
        UUID subscriptionId = subscriptionId(listed, tenant.tenantId());
        assertThat(api.get("/api/v1/platform/subscriptions/" + subscriptionId, api.adminToken()).text("status"))
                .isEqualTo("TRIAL");

        Response secondStore = api.post("/api/v1/stores", tenant.ownerToken(),
                TestApi.storeRequest("Filial Basic", null));
        assertThat(secondStore.status()).isEqualTo(422);
        assertThat(secondStore.body().path("detail").asText()).contains("1 loja");

        Response upgraded = api.post("/api/v1/platform/subscriptions/" + subscriptionId + "/change-plan",
                api.adminToken(),
                Map.of("planId", "11111111-1111-4111-8111-111111111103", "billingCycle", "MONTHLY"));
        assertThat(upgraded.status()).as(upgraded.body().toString()).isEqualTo(200);
        assertThat(upgraded.body().path("plan").path("code").asText()).isEqualTo("ENTERPRISE");

        UUID filial = api.createStore(tenant.ownerToken(), "Filial Enterprise");
        assertThat(filial).isNotNull();

        Response paid = api.post("/api/v1/platform/subscriptions/" + subscriptionId + "/payments", api.adminToken(),
                Map.of("amount", "799.00", "paid", true, "reference", "REC-IT"));
        assertThat(paid.status()).isEqualTo(200);
        assertThat(paid.text("status")).isEqualTo("PAID");

        Response metrics = api.get("/api/v1/platform/metrics", api.adminToken());
        assertThat(metrics.status()).isEqualTo(200);
        assertThat(metrics.body().path("companies").asLong()).isGreaterThanOrEqualTo(1);

        Response delinquent = api.post("/api/v1/platform/subscriptions/" + subscriptionId + "/mark-delinquent",
                api.adminToken(), Map.of());
        assertThat(delinquent.status()).isEqualTo(200);
        assertThat(delinquent.text("status")).isEqualTo("PAST_DUE");
        assertThat(api.login(tenant.ownerEmail(), TestApi.USER_PASSWORD).code()).isEqualTo("TENANT_SUSPENDED");

        Response reactivated = api.post("/api/v1/platform/subscriptions/" + subscriptionId + "/reactivate",
                api.adminToken(), Map.of());
        assertThat(reactivated.status()).isEqualTo(200);
        assertThat(api.login(tenant.ownerEmail(), TestApi.USER_PASSWORD).status()).isEqualTo(200);
    }

    private static UUID subscriptionId(Response listed, UUID tenantId) {
        for (var row : listed.body()) {
            if (tenantId.toString().equals(row.path("tenantId").asText())) {
                return UUID.fromString(row.path("id").asText());
            }
        }
        throw new AssertionError("Assinatura não encontrada para " + tenantId + ": " + listed.body());
    }
}
