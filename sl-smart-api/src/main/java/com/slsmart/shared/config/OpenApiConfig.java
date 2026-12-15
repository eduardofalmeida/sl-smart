package com.slsmart.shared.config;

import io.swagger.v3.oas.models.Components;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Contact;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.security.SecurityRequirement;
import io.swagger.v3.oas.models.security.SecurityScheme;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.info.BuildProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration(proxyBeanMethods = false)
public class OpenApiConfig {

    public static final String BEARER_SCHEME = "bearerAuth";

    @Bean
    public OpenAPI slSmartOpenApi(ObjectProvider<BuildProperties> buildProperties) {
        BuildProperties build = buildProperties.getIfAvailable();
        String version = build != null ? build.getVersion() : "dev";
        return new OpenAPI()
                .info(new Info()
                        .title("SL Smart API")
                        .version(version)
                        .description("""
                                API do SL Smart — gestão comercial para adegas, bares e restaurantes.

                                **Autenticação:** envie `Authorization: Bearer <access token>`. Endpoints sob \
                                `/api/v1/public/**` não exigem autenticação.

                                **Erros:** todas as falhas seguem RFC 7807 (`application/problem+json`) com os \
                                campos adicionais `code`, `timestamp`, `path`, `details` e `requestId`.

                                **Rastreabilidade:** envie `X-Request-Id` (8–64 caracteres `[A-Za-z0-9._-]`) para \
                                correlacionar a requisição; caso contrário, o servidor gera um identificador.""")
                        .contact(new Contact().name("SL Smart")))
                .components(new Components()
                        .addSecuritySchemes(BEARER_SCHEME, new SecurityScheme()
                                .type(SecurityScheme.Type.HTTP)
                                .scheme("bearer")
                                .bearerFormat("JWT")
                                .description("Access token JWT com validade de 15 minutos.")))
                .addSecurityItem(new SecurityRequirement().addList(BEARER_SCHEME));
    }
}
