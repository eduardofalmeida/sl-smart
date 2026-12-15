package com.slsmart.foundation;

import static org.assertj.core.api.Assertions.assertThat;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.slsmart.support.IntegrationTest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.web.client.TestRestTemplate;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;

@IntegrationTest
class OpenApiIntegrationTest {

    @Autowired
    private TestRestTemplate rest;

    @Autowired
    private ObjectMapper objectMapper;

    @Test
    void openApiDocumentDescribesApiAndJwtScheme() throws Exception {
        ResponseEntity<String> response = rest.getForEntity("/v3/api-docs", String.class);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
        JsonNode doc = objectMapper.readTree(response.getBody());
        assertThat(doc.at("/info/title").asText()).isEqualTo("SL Smart API");
        assertThat(doc.at("/components/securitySchemes/bearerAuth/scheme").asText()).isEqualTo("bearer");
        assertThat(doc.at("/components/securitySchemes/bearerAuth/bearerFormat").asText()).isEqualTo("JWT");
        assertThat(doc.at("/paths/~1api~1v1~1public~1system~1status/get/tags/0").asText()).isEqualTo("Sistema");
    }

    @Test
    void publicEndpointsAreDocumentedWithoutSecurityRequirement() throws Exception {
        JsonNode doc = objectMapper.readTree(rest.getForObject("/v3/api-docs", String.class));

        JsonNode security = doc.at("/paths/~1api~1v1~1public~1system~1status/get/security");
        assertThat(security.isArray()).isTrue();
        assertThat(security).isEmpty();
    }

    @Test
    void swaggerUiIsServed() {
        ResponseEntity<String> response = rest.getForEntity("/swagger-ui/index.html", String.class);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(response.getBody()).contains("swagger-ui");
    }
}
