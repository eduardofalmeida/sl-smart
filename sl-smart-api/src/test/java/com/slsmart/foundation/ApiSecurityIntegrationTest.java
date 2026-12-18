package com.slsmart.foundation;

import static org.assertj.core.api.Assertions.assertThat;

import com.nimbusds.jose.jwk.source.ImmutableSecret;
import com.nimbusds.jose.proc.SecurityContext;
import com.slsmart.shared.config.SlSmartProperties;
import com.slsmart.shared.security.TokenClaims;
import com.slsmart.support.IntegrationTest;
import com.slsmart.support.TestApi;
import java.security.SecureRandom;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import javax.crypto.spec.SecretKeySpec;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.web.client.TestRestTemplate;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.security.oauth2.jwt.NimbusJwtEncoder;

@IntegrationTest
class ApiSecurityIntegrationTest {

    @Autowired
    private TestRestTemplate rest;

    @Autowired
    private JwtEncoder jwtEncoder;

    @Autowired
    private SlSmartProperties properties;

    @Autowired
    private TestApi api;

    @Test
    @SuppressWarnings("rawtypes")
    void publicStatusEndpointIsReachableWithoutAuthentication() {
        ResponseEntity<Map> response = rest.getForEntity("/api/v1/public/system/status", Map.class);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(response.getBody()).containsEntry("application", "SL Smart API").containsKeys("version", "serverTime");
        assertThat(response.getHeaders().getFirst("X-Request-Id")).isNotBlank();
    }

    @Test
    void protectedEndpointWithoutTokenReturnsProblemDetail401() {
        ResponseEntity<Map<String, Object>> response = exchange("/api/v1/qualquer-recurso", null, Map.of());

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.UNAUTHORIZED);
        assertThat(response.getHeaders().getContentType()).isNotNull();
        assertThat(response.getHeaders().getContentType().isCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON)).isTrue();
        assertProblem(response.getBody(), "UNAUTHORIZED", 401, "/api/v1/qualquer-recurso");
    }

    @Test
    void validTokenIsAcceptedAndUnknownRouteReturnsProblemDetail404() {
        ResponseEntity<Map<String, Object>> response =
                exchange("/api/v1/recurso-inexistente", activeUserToken(), Map.of());

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);
        assertProblem(response.getBody(), "RESOURCE_NOT_FOUND", 404, "/api/v1/recurso-inexistente");
    }

    @Test
    void validTokenGrantsAccessToProtectedActuatorEndpoint() {
        ResponseEntity<Map<String, Object>> response = exchange("/actuator/metrics", activeUserToken(), Map.of());

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
    }

    /** D-112: a sessão é revalidada no banco; assinatura válida não basta para um usuário que não existe. */
    @Test
    void signedTokenOfUnknownUserIsRejected() {
        ResponseEntity<Map<String, Object>> response =
                exchange("/api/v1/recurso-inexistente", validToken(Instant.now().plusSeconds(300)), Map.of());

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.UNAUTHORIZED);
        assertProblem(response.getBody(), "SESSION_EXPIRED", 401, "/api/v1/recurso-inexistente");
    }

    @Test
    void protectedActuatorEndpointRequiresAuthentication() {
        ResponseEntity<Map<String, Object>> response = exchange("/actuator/prometheus", null, Map.of());

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.UNAUTHORIZED);
    }

    @Test
    void expiredTokenIsRejected() {
        ResponseEntity<Map<String, Object>> response =
                exchange("/actuator/metrics", validToken(Instant.now().minusSeconds(600)), Map.of());

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.UNAUTHORIZED);
        assertProblem(response.getBody(), "UNAUTHORIZED", 401, "/actuator/metrics");
    }

    @Test
    void tokenSignedWithAnotherKeyIsRejected() {
        byte[] otherKey = new byte[64];
        new SecureRandom().nextBytes(otherKey);
        JwtEncoder foreignEncoder = new NimbusJwtEncoder(
                new ImmutableSecret<SecurityContext>(new SecretKeySpec(otherKey, "HmacSHA256")));

        String token = encode(foreignEncoder, properties.security().jwt().issuer(), Instant.now().plusSeconds(300));
        ResponseEntity<Map<String, Object>> response = exchange("/actuator/metrics", token, Map.of());

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.UNAUTHORIZED);
    }

    @Test
    void tokenFromAnotherIssuerIsRejected() {
        String token = encode(jwtEncoder, "emissor-desconhecido", Instant.now().plusSeconds(300));

        ResponseEntity<Map<String, Object>> response = exchange("/actuator/metrics", token, Map.of());

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.UNAUTHORIZED);
    }

    @Test
    void signedTokenWithoutPrincipalClaimsIsRejected() {
        String token = encode(jwtEncoder,
                baseClaims(properties.security().jwt().issuer(), Instant.now().plusSeconds(300)).build());

        ResponseEntity<Map<String, Object>> response = exchange("/actuator/metrics", token, Map.of());

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.UNAUTHORIZED);
    }

    @Test
    void validClientRequestIdIsEchoedAndUnsafeOneIsReplaced() {
        ResponseEntity<Map<String, Object>> echoed =
                exchange("/api/v1/public/system/status", null, Map.of("X-Request-Id", "pdv-req-12345678"));
        ResponseEntity<Map<String, Object>> replaced =
                exchange("/api/v1/public/system/status", null, Map.of("X-Request-Id", "<script>alert(1)</script>"));

        assertThat(echoed.getHeaders().getFirst("X-Request-Id")).isEqualTo("pdv-req-12345678");
        assertThat(replaced.getHeaders().getFirst("X-Request-Id")).doesNotContain("<").hasSize(36);
    }

    @Test
    void errorResponsesCarryTheRequestId() {
        ResponseEntity<Map<String, Object>> response =
                exchange("/api/v1/protegido", null, Map.of("X-Request-Id", "rastreio-erro-0001"));

        assertThat(response.getBody()).containsEntry("requestId", "rastreio-erro-0001");
    }

    @Test
    void corsPreflightAllowsConfiguredOriginOnly() {
        HttpHeaders allowed = new HttpHeaders();
        allowed.setOrigin("http://localhost:5173");
        allowed.setAccessControlRequestMethod(HttpMethod.GET);
        allowed.setAccessControlRequestHeaders(List.of("Authorization", "X-Store-Id"));
        HttpHeaders denied = new HttpHeaders();
        denied.setOrigin("https://site-malicioso.example");
        denied.setAccessControlRequestMethod(HttpMethod.GET);

        ResponseEntity<String> allowedResponse = rest.exchange("/api/v1/public/system/status",
                HttpMethod.OPTIONS, new HttpEntity<>(allowed), String.class);
        ResponseEntity<String> deniedResponse = rest.exchange("/api/v1/public/system/status",
                HttpMethod.OPTIONS, new HttpEntity<>(denied), String.class);

        assertThat(allowedResponse.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(allowedResponse.getHeaders().getAccessControlAllowOrigin()).isEqualTo("http://localhost:5173");
        assertThat(deniedResponse.getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN);
    }

    @Test
    @SuppressWarnings("rawtypes")
    void securityHeadersArePresent() {
        ResponseEntity<Map> response = rest.getForEntity("/api/v1/public/system/status", Map.class);

        assertThat(response.getHeaders().getFirst("X-Content-Type-Options")).isEqualTo("nosniff");
        assertThat(response.getHeaders().getFirst("X-Frame-Options")).isEqualTo("DENY");
        assertThat(response.getHeaders().getFirst("Referrer-Policy")).isEqualTo("no-referrer");
    }

    private String activeUserToken() {
        return api.onboard("Seguranca " + UUID.randomUUID().toString().substring(0, 6)).ownerToken();
    }

    private String validToken(Instant expiresAt) {
        return encode(jwtEncoder, properties.security().jwt().issuer(), expiresAt);
    }

    private static String encode(JwtEncoder encoder, String issuer, Instant expiresAt) {
        return encode(encoder, baseClaims(issuer, expiresAt)
                .claim(TokenClaims.PRINCIPAL_TYPE, "USER")
                .build());
    }

    private static JwtClaimsSet.Builder baseClaims(String issuer, Instant expiresAt) {
        return JwtClaimsSet.builder()
                .issuer(issuer)
                .subject("00000000-0000-0000-0000-000000000001")
                .issuedAt(expiresAt.minusSeconds(900))
                .expiresAt(expiresAt)
                .claim(TokenClaims.TENANT_ID, "00000000-0000-0000-0000-0000000000aa")
                .claim(TokenClaims.ROLES, List.of("OWNER"))
                .claim(TokenClaims.PERMISSIONS, List.of("REPORTS_VIEW"));
    }

    private static String encode(JwtEncoder encoder, JwtClaimsSet claims) {
        JwsHeader header = JwsHeader.with(MacAlgorithm.HS256).build();
        return encoder.encode(JwtEncoderParameters.from(header, claims)).getTokenValue();
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    private ResponseEntity<Map<String, Object>> exchange(String path, String token, Map<String, String> extraHeaders) {
        HttpHeaders headers = new HttpHeaders();
        headers.setAccept(List.of(MediaType.APPLICATION_JSON, MediaType.APPLICATION_PROBLEM_JSON));
        if (token != null) {
            headers.setBearerAuth(token);
        }
        extraHeaders.forEach(headers::set);
        ResponseEntity<Map> response = rest.exchange(path, HttpMethod.GET, new HttpEntity<>(headers), Map.class);
        return (ResponseEntity<Map<String, Object>>) (ResponseEntity) response;
    }

    private static void assertProblem(Map<String, Object> body, String code, int status, String path) {
        assertThat(body).isNotNull();
        assertThat(body).containsEntry("code", code)
                .containsEntry("status", status)
                .containsEntry("path", path)
                .containsKeys("type", "title", "detail", "timestamp", "details", "requestId");
        assertThat(body.get("type").toString()).startsWith("urn:slsmart:problem:");
    }
}
