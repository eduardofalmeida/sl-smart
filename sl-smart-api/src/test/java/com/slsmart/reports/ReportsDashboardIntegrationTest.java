package com.slsmart.reports;

import static org.assertj.core.api.Assertions.assertThat;

import com.slsmart.support.IntegrationTest;
import com.slsmart.support.TestApi;
import com.slsmart.support.TestApi.Response;
import com.slsmart.support.TestApi.TenantFixture;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;

@IntegrationTest
class ReportsDashboardIntegrationTest {

    @Autowired
    private TestApi api;

    private TenantFixture tenant;
    private String from;
    private String to;

    @BeforeEach
    void setUp() {
        tenant = api.onboard("Adega Rel " + UUID.randomUUID().toString().substring(0, 6));
        Instant now = Instant.parse("2026-10-30T18:00:00Z");
        from = now.minus(7, ChronoUnit.DAYS).toString();
        to = now.plus(1, ChronoUnit.DAYS).toString();
    }

    @Test
    void dashboardReportsAndCsvUseRealTenantScope() {
        Response dashboard = api.get("/api/v1/dashboard?from=" + from + "&to=" + to + "&allStores=true",
                tenant.ownerToken());
        assertThat(dashboard.status()).as(dashboard.body().toString()).isEqualTo(200);
        assertThat(dashboard.body().path("sales").path("count").asLong()).isZero();
        assertThat(dashboard.body().path("sales").path("revenue").decimalValue()).isEqualByComparingTo("0");

        Response sales = api.get("/api/v1/reports?kind=SALES&from=" + from + "&to=" + to + "&allStores=true",
                tenant.ownerToken());
        assertThat(sales.status()).as(sales.body().toString()).isEqualTo(200);
        assertThat(sales.body().path("kind").asText()).isEqualTo("SALES");
        assertThat(sales.body().path("headers").isArray()).isTrue();

        ResponseEntity<byte[]> csv = api.download(
                "/api/v1/reports/export?kind=SALES&from=" + from + "&to=" + to + "&allStores=true&format=csv",
                tenant.ownerToken(), Map.of());
        assertThat(csv.getStatusCode().value()).isEqualTo(200);
        assertThat(csv.getHeaders().getContentType()).isNotNull();
        assertThat(csv.getHeaders().getContentType().toString()).contains("csv");
        assertThat(csv.getBody()).isNotEmpty();
    }
}
