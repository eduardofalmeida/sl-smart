package com.slsmart.shared.tenant;

import javax.sql.DataSource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.config.BeanPostProcessor;
import org.springframework.boot.context.event.ApplicationStartedEvent;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.event.EventListener;
import org.springframework.jdbc.core.JdbcTemplate;

@Slf4j
@Configuration(proxyBeanMethods = false)
public class TenantDataSourceConfig {

    private static final String PRIVILEGE_QUERY =
            "select rolsuper or rolbypassrls from pg_roles where rolname = current_user";

    private static final String OWNERSHIP_QUERY = """
            select exists (
                select 1
                from pg_class c
                join pg_namespace n on n.oid = c.relnamespace
                where n.nspname = 'public'
                  and c.relkind = 'r'
                  and c.relrowsecurity
                  and c.relowner = (select oid from pg_roles where rolname = current_user)
            )
            """;

    /** Envolve o DataSource principal da aplicação (o Flyway usa um DataSource próprio). */
    @Bean
    static BeanPostProcessor tenantAwareDataSourcePostProcessor() {
        return new BeanPostProcessor() {
            @Override
            public Object postProcessAfterInitialization(Object bean, String beanName) {
                if ("dataSource".equals(beanName) && bean instanceof DataSource dataSource
                        && !(bean instanceof TenantAwareDataSource)) {
                    return new TenantAwareDataSource(dataSource);
                }
                return bean;
            }
        };
    }

    /**
     * Impede a inicialização se o usuário de banco da aplicação ignorar Row Level Security
     * (superusuário ou BYPASSRLS): nesse caso o isolamento no banco seria silenciosamente inexistente.
     */
    @Bean
    RlsSafetyCheck rlsSafetyCheck(JdbcTemplate jdbcTemplate) {
        return new RlsSafetyCheck(jdbcTemplate);
    }

    public static class RlsSafetyCheck {

        private final JdbcTemplate jdbcTemplate;

        RlsSafetyCheck(JdbcTemplate jdbcTemplate) {
            this.jdbcTemplate = jdbcTemplate;
        }

        @EventListener(ApplicationStartedEvent.class)
        public void verify() {
            Boolean privileged = jdbcTemplate.queryForObject(PRIVILEGE_QUERY, Boolean.class);
            if (!Boolean.FALSE.equals(privileged)) {
                throw new IllegalStateException("O usuário de banco da aplicação ignora Row Level Security "
                        + "(superusuário ou BYPASSRLS). Configure SLSMART_DB_USERNAME com o usuário de aplicação.");
            }
            Boolean ownsProtectedTable = jdbcTemplate.queryForObject(OWNERSHIP_QUERY, Boolean.class);
            if (Boolean.TRUE.equals(ownsProtectedTable)) {
                throw new IllegalStateException("O usuário de banco da aplicação é dono de tabela com RLS. "
                        + "O dono ignora a política quando FORCE ROW LEVEL SECURITY não está ativo. "
                        + "Use o usuário criado pelo callback de migration.");
            }
            log.info("Row Level Security ativa para o usuário de banco da aplicação.");
        }
    }
}
