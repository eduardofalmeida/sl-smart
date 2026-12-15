package com.slsmart.shared.config;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.boot.SpringApplication;
import org.springframework.mock.env.MockEnvironment;

class LocalDotEnvEnvironmentPostProcessorTest {

    @Test
    void parseIgnoresCommentsAndUnquotes() {
        Map<String, String> values = LocalDotEnvEnvironmentPostProcessor.parse(List.of(
                "# comentário",
                "STORAGE_ACCESS_KEY=chave",
                "export STORAGE_SECRET_KEY=\"segredo com espaço\"",
                "EMPTY=",
                "INVALID"));
        assertThat(values).containsEntry("STORAGE_ACCESS_KEY", "chave")
                .containsEntry("STORAGE_SECRET_KEY", "segredo com espaço")
                .containsEntry("EMPTY", "")
                .doesNotContainKey("INVALID");
    }

    @Test
    void aliasesMapComposeNamesAndSkipActiveProfile() {
        Map<String, Object> mapped = LocalDotEnvEnvironmentPostProcessor.withAliases(Map.ofEntries(
                Map.entry("STORAGE_ACCESS_KEY", "ak"),
                Map.entry("STORAGE_SECRET_KEY", "sk"),
                Map.entry("STORAGE_BUCKET", "midia"),
                Map.entry("STORAGE_PORT", "8333"),
                Map.entry("POSTGRES_DB", "slsmart"),
                Map.entry("POSTGRES_PORT", "5432"),
                Map.entry("POSTGRES_APP_USER", "slsmart_app"),
                Map.entry("POSTGRES_APP_PASSWORD", "app-pass"),
                Map.entry("POSTGRES_USER", "slsmart"),
                Map.entry("POSTGRES_PASSWORD", "owner-pass"),
                Map.entry("REDIS_PASSWORD", "redis-pass"),
                Map.entry("REDIS_PORT", "6379"),
                Map.entry("SPRING_PROFILES_ACTIVE", "prod")));
        assertThat(mapped)
                .containsEntry("SLSMART_STORAGE_ACCESS_KEY", "ak")
                .containsEntry("SLSMART_STORAGE_SECRET_KEY", "sk")
                .containsEntry("SLSMART_STORAGE_BUCKET", "midia")
                .containsEntry("SLSMART_STORAGE_ENDPOINT", "http://localhost:8333")
                .containsEntry("SLSMART_DB_URL", "jdbc:postgresql://localhost:5432/slsmart")
                .containsEntry("SLSMART_DB_USERNAME", "slsmart_app")
                .containsEntry("SLSMART_DB_PASSWORD", "app-pass")
                .containsEntry("SLSMART_REDIS_PASSWORD", "redis-pass")
                .containsEntry("slsmart.storage.access-key", "ak")
                .containsEntry("slsmart.storage.secret-key", "sk")
                .doesNotContainKey("SPRING_PROFILES_ACTIVE");
    }

    @Test
    void blankCorsDoesNotOverrideTheDevDefault() {
        Map<String, Object> mapped = LocalDotEnvEnvironmentPostProcessor.withAliases(Map.of(
                "SLSMART_CORS_ALLOWED_ORIGINS", "  "));
        assertThat(mapped).doesNotContainKey("SLSMART_CORS_ALLOWED_ORIGINS");
    }

    @Test
    void skipsTestProfile() {
        MockEnvironment environment = new MockEnvironment();
        environment.setActiveProfiles("test");
        new LocalDotEnvEnvironmentPostProcessor()
                .postProcessEnvironment(environment, new SpringApplication());
        assertThat(environment.getPropertySources().contains(LocalDotEnvEnvironmentPostProcessor.PROPERTY_SOURCE))
                .isFalse();
    }
}
