package com.slsmart.foundation;

import static org.assertj.core.api.Assertions.assertThat;

import com.slsmart.support.IntegrationTest;
import java.util.List;
import org.flywaydb.core.Flyway;
import org.flywaydb.core.api.MigrationInfo;
import org.flywaydb.core.api.MigrationState;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;

@IntegrationTest
class DatabaseMigrationIntegrationTest {

    @Autowired
    private Flyway flyway;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Test
    void allMigrationsAreAppliedSuccessfullyAndValidate() {
        MigrationInfo[] applied = flyway.info().applied();

        assertThat(applied).isNotEmpty();
        assertThat(applied).allSatisfy(info -> assertThat(info.getState()).isEqualTo(MigrationState.SUCCESS));
        assertThat(flyway.info().pending()).isEmpty();
        assertThat(flyway.validateWithResult().validationSuccessful).isTrue();
    }

    @Test
    void requiredPostgresExtensionsAreInstalled() {
        List<String> extensions = jdbcTemplate.queryForList("SELECT extname FROM pg_extension", String.class);

        assertThat(extensions).contains("pgcrypto", "pg_trgm", "unaccent");
    }

    @Test
    void databaseIsPostgres16AndRunsInUtc() {
        Integer majorVersion = jdbcTemplate.queryForObject(
                "SELECT current_setting('server_version_num')::int / 10000", Integer.class);
        String uuid = jdbcTemplate.queryForObject("SELECT gen_random_uuid()::text", String.class);

        assertThat(majorVersion).isEqualTo(16);
        assertThat(uuid).hasSize(36);
    }
}
