package com.slsmart.support;

import java.time.Duration;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.context.annotation.Bean;
import org.springframework.test.context.DynamicPropertyRegistrar;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.containers.wait.strategy.Wait;
import org.testcontainers.utility.DockerImageName;

/**
 * Contêineres reais de PostgreSQL 16, Redis 7 e SeaweedFS (S3) compartilhados pelos testes de integração.
 * Não usar H2: as migrations e os recursos do PostgreSQL (extensões, RLS, locks) precisam ser validados.
 *
 * <p>Como em produção, o Flyway usa o dono do schema (superusuário do contêiner) e a aplicação usa
 * {@value #APP_USER}, criado pelas migrations sem BYPASSRLS — os testes exercitam o RLS de verdade.
 */
@TestConfiguration(proxyBeanMethods = false)
public class TestcontainersConfiguration {

    public static final String APP_USER = "slsmart_app";
    public static final String APP_PASSWORD = "app-test-password";
    public static final String SEAWEEDFS_IMAGE = "chrislusf/seaweedfs:4.51";
    static final String STORAGE_ACCESS_KEY = "test-access-key";
    static final String STORAGE_SECRET_KEY = "test-secret-key-0123456789";

    /** Mesmo comando do docker-compose: credenciais S3 geradas a partir das variáveis de ambiente. */
    public static final String SEAWEEDFS_COMMAND = """
            umask 077
            printf '{"identities":[{"name":"app","credentials":[{"accessKey":"%s","secretKey":"%s"}],\
            "actions":["Admin","Read","Write","List","Tagging"]}]}' "$S3_ACCESS_KEY" "$S3_SECRET_KEY" > /data/s3.json
            chown seaweed:seaweed /data/s3.json
            exec /entrypoint.sh server -dir=/data -ip.bind=0.0.0.0 -s3 -s3.port=8333 -s3.config=/data/s3.json \
            -master.volumeSizeLimitMB=256 -volume.max=0
            """;

    @Bean
    PostgreSQLContainer<?> postgresContainer() {
        return new PostgreSQLContainer<>(DockerImageName.parse("postgres:16-alpine"));
    }

    @Bean
    DynamicPropertyRegistrar postgresProperties(PostgreSQLContainer<?> postgres) {
        return registry -> {
            registry.add("spring.datasource.url", postgres::getJdbcUrl);
            registry.add("spring.datasource.username", () -> APP_USER);
            registry.add("spring.datasource.password", () -> APP_PASSWORD);
            registry.add("spring.flyway.user", postgres::getUsername);
            registry.add("spring.flyway.password", postgres::getPassword);
        };
    }

    @Bean
    @ServiceConnection(name = "redis")
    GenericContainer<?> redisContainer() {
        return new GenericContainer<>(DockerImageName.parse("redis:7-alpine")).withExposedPorts(6379);
    }

    @Bean
    GenericContainer<?> storageContainer() {
        return new GenericContainer<>(DockerImageName.parse(SEAWEEDFS_IMAGE))
                .withEnv("S3_ACCESS_KEY", STORAGE_ACCESS_KEY)
                .withEnv("S3_SECRET_KEY", STORAGE_SECRET_KEY)
                .withCreateContainerCmdModifier(cmd -> cmd.withEntrypoint("sh", "-c").withCmd(SEAWEEDFS_COMMAND))
                .withExposedPorts(8333)
                .waitingFor(Wait.forHttp("/").forPort(8333).forStatusCode(403)
                        .withStartupTimeout(Duration.ofMinutes(2)));
    }

    @Bean
    DynamicPropertyRegistrar storageProperties(GenericContainer<?> storageContainer) {
        return registry -> {
            registry.add("slsmart.storage.endpoint",
                    () -> "http://" + storageContainer.getHost() + ":" + storageContainer.getMappedPort(8333));
            registry.add("slsmart.storage.access-key", () -> STORAGE_ACCESS_KEY);
            registry.add("slsmart.storage.secret-key", () -> STORAGE_SECRET_KEY);
            registry.add("slsmart.storage.bucket", () -> "slsmart-test");
        };
    }
}
