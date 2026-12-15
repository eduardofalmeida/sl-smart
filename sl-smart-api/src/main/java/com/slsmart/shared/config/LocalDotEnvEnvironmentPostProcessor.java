package com.slsmart.shared.config;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.env.EnvironmentPostProcessor;
import org.springframework.core.Ordered;
import org.springframework.core.env.ConfigurableEnvironment;
import org.springframework.core.env.MapPropertySource;
import org.springframework.core.env.Profiles;

/**
 * Carrega o {@code .env} da raiz do repositório quando a API sobe fora do Docker (IDE / Maven).
 * Não sobrescreve variáveis já definidas e não roda em {@code test} (Testcontainers define as suas).
 */
public class LocalDotEnvEnvironmentPostProcessor implements EnvironmentPostProcessor, Ordered {

    static final String PROPERTY_SOURCE = "slsmartDotEnv";
    private static final List<String> SKIP_PROFILES = List.of("test");

    @Override
    public void postProcessEnvironment(ConfigurableEnvironment environment, SpringApplication application) {
        if (SKIP_PROFILES.stream().anyMatch(profile -> environment.acceptsProfiles(Profiles.of(profile)))) {
            return;
        }
        Path file = locateEnvFile();
        if (file == null) {
            System.out.println("[sl-smart] Nenhum .env encontrado a partir de " + System.getProperty("user.dir")
                    + ". No IntelliJ, working directory deve ser sl-smart-api (o .env fica na pasta pai).");
            return;
        }
        Map<String, Object> loaded = withAliases(parse(readLines(file)));
        loaded.entrySet().removeIf(entry -> hasValue(environment, entry.getKey()));
        if (loaded.isEmpty()) {
            return;
        }
        MapPropertySource source = new MapPropertySource(PROPERTY_SOURCE, loaded);
        // addFirst: vence variáveis vazias que o IntelliJ injeta no Environment.
        environment.getPropertySources().addFirst(source);
        System.out.println("[sl-smart] Credenciais locais carregadas de " + file.toAbsolutePath());
    }

    @Override
    public int getOrder() {
        return Ordered.HIGHEST_PRECEDENCE;
    }

    static Map<String, String> parse(List<String> lines) {
        Map<String, String> values = new LinkedHashMap<>();
        for (String raw : lines) {
            String line = raw.trim();
            if (line.isEmpty() || line.startsWith("#")) {
                continue;
            }
            if (line.startsWith("export ")) {
                line = line.substring(7).trim();
            }
            int eq = line.indexOf('=');
            if (eq <= 0) {
                continue;
            }
            String key = line.substring(0, eq).trim();
            String value = unquote(line.substring(eq + 1).trim());
            if (!key.isEmpty()) {
                values.put(key, value);
            }
        }
        return values;
    }

    static Map<String, Object> withAliases(Map<String, String> values) {
        Map<String, Object> mapped = new LinkedHashMap<>(values);
        copy(mapped, values, "SLSMART_STORAGE_ACCESS_KEY", "STORAGE_ACCESS_KEY");
        copy(mapped, values, "SLSMART_STORAGE_SECRET_KEY", "STORAGE_SECRET_KEY");
        copy(mapped, values, "SLSMART_STORAGE_BUCKET", "STORAGE_BUCKET");
        copy(mapped, values, "SLSMART_DB_USERNAME", "POSTGRES_APP_USER");
        copy(mapped, values, "SLSMART_DB_PASSWORD", "POSTGRES_APP_PASSWORD");
        copy(mapped, values, "SLSMART_DB_MIGRATION_USERNAME", "POSTGRES_USER");
        copy(mapped, values, "SLSMART_DB_MIGRATION_PASSWORD", "POSTGRES_PASSWORD");
        copy(mapped, values, "SLSMART_REDIS_PASSWORD", "REDIS_PASSWORD");
        if (!mapped.containsKey("SLSMART_DB_URL") && values.containsKey("POSTGRES_DB")) {
            String port = values.getOrDefault("POSTGRES_PORT", "5432");
            mapped.put("SLSMART_DB_URL", "jdbc:postgresql://localhost:" + port + "/" + values.get("POSTGRES_DB"));
        }
        if (!mapped.containsKey("SLSMART_REDIS_HOST")) {
            mapped.put("SLSMART_REDIS_HOST", "localhost");
        }
        if (!mapped.containsKey("SLSMART_REDIS_PORT")) {
            mapped.put("SLSMART_REDIS_PORT", values.getOrDefault("REDIS_PORT", "6379"));
        }
        if (!mapped.containsKey("SLSMART_STORAGE_ENDPOINT")) {
            mapped.put("SLSMART_STORAGE_ENDPOINT",
                    "http://localhost:" + values.getOrDefault("STORAGE_PORT", "8333"));
        }
        copy(mapped, values, "slsmart.storage.access-key", "STORAGE_ACCESS_KEY");
        copy(mapped, values, "slsmart.storage.secret-key", "STORAGE_SECRET_KEY");
        copy(mapped, values, "slsmart.storage.bucket", "STORAGE_BUCKET");
        if (!mapped.containsKey("slsmart.storage.endpoint") && mapped.containsKey("SLSMART_STORAGE_ENDPOINT")) {
            mapped.put("slsmart.storage.endpoint", mapped.get("SLSMART_STORAGE_ENDPOINT"));
        }
        mapped.remove("SPRING_PROFILES_ACTIVE");
        mapped.entrySet().removeIf(entry -> entry.getValue() == null || entry.getValue().toString().isBlank());
        return mapped;
    }

    private static void copy(Map<String, Object> target, Map<String, String> source, String dest, String origin) {
        if (!target.containsKey(dest) && source.containsKey(origin)) {
            target.put(dest, source.get(origin));
        }
    }

    private static String unquote(String value) {
        if (value.length() >= 2
                && ((value.startsWith("\"") && value.endsWith("\"")) || (value.startsWith("'") && value.endsWith("'")))) {
            return value.substring(1, value.length() - 1);
        }
        return value;
    }

    private static boolean hasValue(ConfigurableEnvironment environment, String key) {
        String value = environment.getProperty(key);
        return value != null && !value.isBlank();
    }

    private static Path locateEnvFile() {
        Path cwd = Path.of(System.getProperty("user.dir", ".")).toAbsolutePath().normalize();
        List<Path> candidates = List.of(cwd.resolve(".env"), cwd.resolve("..").resolve(".env").normalize());
        for (Path candidate : candidates) {
            if (Files.isRegularFile(candidate)) {
                return candidate;
            }
        }
        for (Path dir = cwd; dir != null; dir = dir.getParent()) {
            Path candidate = dir.resolve(".env");
            if (Files.isRegularFile(candidate)) {
                return candidate;
            }
        }
        return null;
    }

    private static List<String> readLines(Path file) {
        try {
            return Files.readAllLines(file, StandardCharsets.UTF_8);
        } catch (IOException ex) {
            throw new IllegalStateException("Não foi possível ler " + file, ex);
        }
    }
}
