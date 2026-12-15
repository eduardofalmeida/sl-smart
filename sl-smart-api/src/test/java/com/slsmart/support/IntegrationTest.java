package com.slsmart.support;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.ActiveProfiles;

/**
 * Teste de integração com a aplicação completa, servidor HTTP real, PostgreSQL e Redis.
 * As propriedades abaixo têm precedência sobre variáveis de ambiente ({@code SLSMART_*}),
 * mantendo os testes independentes de um {@code .env} carregado no shell.
 */
@Target(ElementType.TYPE)
@Retention(RetentionPolicy.RUNTIME)
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = {
        "slsmart.security.jwt.secret=",
        "slsmart.security.jwt.issuer=sl-smart",
        "slsmart.security.jwt.allow-ephemeral-secret=true",
        "slsmart.security.refresh-token.cookie-secure=true",
        "slsmart.security.bootstrap-admin.email=" + TestApi.ADMIN_EMAIL,
        "slsmart.security.bootstrap-admin.password=" + TestApi.ADMIN_BOOTSTRAP_PASSWORD,
        "slsmart.security.bootstrap-admin.full-name=Administrador de Testes",
        "slsmart.cors.allowed-origins=http://localhost:5173",
        "springdoc.api-docs.enabled=true",
        "springdoc.swagger-ui.enabled=true",
        "slsmart.fiscal.provider=mock"
})
@Import({TestcontainersConfiguration.class, TestApiConfiguration.class})
@ActiveProfiles("test")
public @interface IntegrationTest {
}
