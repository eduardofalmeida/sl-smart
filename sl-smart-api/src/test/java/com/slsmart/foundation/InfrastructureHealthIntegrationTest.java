package com.slsmart.foundation;

import static org.assertj.core.api.Assertions.assertThat;

import com.slsmart.support.IntegrationTest;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.actuate.health.HealthEndpoint;
import org.springframework.boot.actuate.health.Status;
import org.springframework.boot.test.web.client.TestRestTemplate;
import org.springframework.cache.Cache;
import org.springframework.cache.CacheManager;
import org.springframework.data.redis.cache.RedisCacheManager;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;

@IntegrationTest
class InfrastructureHealthIntegrationTest {

    @Autowired
    private TestRestTemplate rest;

    @Autowired
    private HealthEndpoint healthEndpoint;

    @Autowired
    private CacheManager cacheManager;

    @Autowired
    private StringRedisTemplate redisTemplate;

    @Test
    @SuppressWarnings("rawtypes")
    void publicHealthAndProbesReportUp() {
        ResponseEntity<Map> health = rest.getForEntity("/actuator/health", Map.class);
        ResponseEntity<Map> liveness = rest.getForEntity("/actuator/health/liveness", Map.class);
        ResponseEntity<Map> readiness = rest.getForEntity("/actuator/health/readiness", Map.class);

        assertThat(health.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(health.getBody()).containsEntry("status", "UP");
        assertThat(liveness.getBody()).containsEntry("status", "UP");
        assertThat(readiness.getBody()).containsEntry("status", "UP");
    }

    @Test
    void databaseAndRedisHealthIndicatorsAreUp() {
        assertThat(healthEndpoint.healthForPath("db").getStatus()).isEqualTo(Status.UP);
        assertThat(healthEndpoint.healthForPath("redis").getStatus()).isEqualTo(Status.UP);
    }

    @Test
    void healthDetailsAreHiddenFromAnonymousUsers() {
        String body = rest.getForObject("/actuator/health", String.class);

        assertThat(body).doesNotContain("components").doesNotContain("postgres");
    }

    @Test
    void cacheIsBackedByRedisWithPrefixAndJsonValues() {
        assertThat(cacheManager).isInstanceOf(RedisCacheManager.class);
        Cache cache = cacheManager.getCache("foundation-test");
        assertThat(cache).isNotNull();

        cache.put("chave", Map.of("nome", "SL Smart"));

        assertThat(cache.get("chave", Map.class)).containsEntry("nome", "SL Smart");
        String raw = redisTemplate.opsForValue().get("slsmart:foundation-test::chave");
        assertThat(raw).contains("\"nome\"").contains("SL Smart");
        Long ttl = redisTemplate.getExpire("slsmart:foundation-test::chave");
        assertThat(ttl).isPositive();
    }
}
