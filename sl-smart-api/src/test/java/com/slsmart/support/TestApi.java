package com.slsmart.support;

import static org.assertj.core.api.Assertions.assertThat;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.boot.test.web.client.TestRestTemplate;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;

/**
 * Cliente HTTP dos testes de integração: chama a API real (porta aleatória), cuida do cookie de refresh e
 * provê cenários prontos (empresa cadastrada pela plataforma, usuários com senha definitiva).
 * Um por contexto Spring, portanto um por banco de testes.
 */
public class TestApi {

    public static final String ADMIN_EMAIL = "admin@plataforma.test";
    public static final String ADMIN_BOOTSTRAP_PASSWORD = "Provisoria2026adm";
    public static final String ADMIN_PASSWORD = "Definitiva2026adm";
    public static final String PROVISIONAL_PASSWORD = "Provisoria2026x";
    public static final String USER_PASSWORD = "Definitiva2026x";
    public static final String REFRESH_COOKIE = "slsmart_rt";

    private final TestRestTemplate rest;
    private final ObjectMapper json;
    private String adminToken;

    public TestApi(TestRestTemplate rest, ObjectMapper json) {
        this.rest = rest;
        this.json = json;
    }

    public record Response(int status, JsonNode body, HttpHeaders headers) {

        public String code() {
            return body == null ? null : body.path("code").asText(null);
        }

        public String text(String field) {
            return body.path(field).asText(null);
        }

        public UUID id() {
            return UUID.fromString(body.path("id").asText());
        }

        public String refreshCookie() {
            List<String> cookies = headers.getOrEmpty(HttpHeaders.SET_COOKIE);
            return cookies.stream()
                    .filter(c -> c.startsWith(REFRESH_COOKIE + "="))
                    .map(c -> c.substring(REFRESH_COOKIE.length() + 1, c.indexOf(';')))
                    .findFirst().orElse(null);
        }

        public String rawSetCookie() {
            return headers.getOrEmpty(HttpHeaders.SET_COOKIE).stream()
                    .filter(c -> c.startsWith(REFRESH_COOKIE + "=")).findFirst().orElse(null);
        }
    }

    /** Sessão autenticada: access token + valor do cookie de refresh. */
    public record Session(String token, String refreshCookie) {
    }

    /** Empresa criada pela plataforma, com o proprietário já com senha definitiva. */
    public record TenantFixture(UUID tenantId, UUID storeId, UUID ownerId, String ownerEmail, String ownerToken) {
    }

    // ---- HTTP -----------------------------------------------------------------------------------

    public Response call(HttpMethod method, String path, String token, Object body, Map<String, String> headers) {
        HttpHeaders httpHeaders = new HttpHeaders();
        httpHeaders.setAccept(List.of(MediaType.APPLICATION_JSON, MediaType.APPLICATION_PROBLEM_JSON));
        if (body != null) {
            httpHeaders.setContentType(MediaType.APPLICATION_JSON);
        }
        if (token != null) {
            httpHeaders.setBearerAuth(token);
        }
        headers.forEach(httpHeaders::set);
        ResponseEntity<String> response = rest.exchange(path, method, new HttpEntity<>(body, httpHeaders), String.class);
        return new Response(response.getStatusCode().value(), parse(response.getBody()), response.getHeaders());
    }

    public Response get(String path, String token) {
        return call(HttpMethod.GET, path, token, null, Map.of());
    }

    public Response get(String path, String token, UUID storeId) {
        return call(HttpMethod.GET, path, token, null, Map.of("X-Store-Id", storeId.toString()));
    }

    public Response post(String path, String token, Object body) {
        return call(HttpMethod.POST, path, token, body, Map.of());
    }

    public Response post(String path, String token, Object body, UUID storeId) {
        return call(HttpMethod.POST, path, token, body, Map.of("X-Store-Id", storeId.toString()));
    }

    public Response post(String path, String token, Object body, UUID storeId, String idempotencyKey) {
        Map<String, String> headers = new LinkedHashMap<>();
        headers.put("X-Store-Id", storeId.toString());
        if (idempotencyKey != null) {
            headers.put("Idempotency-Key", idempotencyKey);
        }
        return call(HttpMethod.POST, path, token, body, headers);
    }

    public Response put(String path, String token, Object body) {
        return call(HttpMethod.PUT, path, token, body, Map.of());
    }

    public Response put(String path, String token, Object body, UUID storeId) {
        return call(HttpMethod.PUT, path, token, body, Map.of("X-Store-Id", storeId.toString()));
    }

    public Response delete(String path, String token) {
        return call(HttpMethod.DELETE, path, token, null, Map.of());
    }

    public Response delete(String path, String token, UUID storeId) {
        return call(HttpMethod.DELETE, path, token, null, Map.of("X-Store-Id", storeId.toString()));
    }

    /** Envio multipart de um arquivo no campo {@code file}. */
    public Response upload(String path, String token, String fileName, byte[] content, Map<String, String> headers) {
        HttpHeaders httpHeaders = new HttpHeaders();
        httpHeaders.setAccept(List.of(MediaType.APPLICATION_JSON, MediaType.APPLICATION_PROBLEM_JSON));
        httpHeaders.setContentType(MediaType.MULTIPART_FORM_DATA);
        if (token != null) {
            httpHeaders.setBearerAuth(token);
        }
        headers.forEach(httpHeaders::set);
        MultiValueMap<String, Object> form = new LinkedMultiValueMap<>();
        form.add("file", new ByteArrayResource(content) {
            @Override
            public String getFilename() {
                return fileName;
            }
        });
        ResponseEntity<String> response = rest.exchange(path, HttpMethod.POST, new HttpEntity<>(form, httpHeaders),
                String.class);
        return new Response(response.getStatusCode().value(), parse(response.getBody()), response.getHeaders());
    }

    /** Download binário (sem interpretar o corpo como JSON). */
    public ResponseEntity<byte[]> download(String path, String token, Map<String, String> headers) {
        HttpHeaders httpHeaders = new HttpHeaders();
        if (token != null) {
            httpHeaders.setBearerAuth(token);
        }
        headers.forEach(httpHeaders::set);
        return rest.exchange(path, HttpMethod.GET, new HttpEntity<>(httpHeaders), byte[].class);
    }

    // ---- Autenticação ---------------------------------------------------------------------------

    public Response login(String email, String password) {
        return post("/api/v1/auth/login", null, Map.of("email", email, "password", password));
    }

    public Session loginOk(String email, String password) {
        Response response = login(email, password);
        assertThat(response.status()).as("login de %s: %s", email, response.body()).isEqualTo(200);
        return new Session(response.text("accessToken"), response.refreshCookie());
    }

    public Response refresh(String refreshCookie) {
        return call(HttpMethod.POST, "/api/v1/auth/refresh", null, null, cookie(refreshCookie));
    }

    public Response logout(String refreshCookie) {
        return call(HttpMethod.POST, "/api/v1/auth/logout", null, null, cookie(refreshCookie));
    }

    public Response changePassword(String token, String current, String next) {
        return post("/api/v1/auth/change-password", token, Map.of("currentPassword", current, "newPassword", next));
    }

    /** Primeiro acesso: login com a senha provisória e troca para {@link #USER_PASSWORD}. */
    public Session activate(String email) {
        Session provisional = loginOk(email, PROVISIONAL_PASSWORD);
        Response changed = changePassword(provisional.token(), PROVISIONAL_PASSWORD, USER_PASSWORD);
        assertThat(changed.status()).as("troca de senha: %s", changed.body()).isEqualTo(200);
        return new Session(changed.text("accessToken"), changed.refreshCookie());
    }

    public synchronized String adminToken() {
        if (adminToken == null) {
            Response login = login(ADMIN_EMAIL, ADMIN_PASSWORD);
            if (login.status() == 200) {
                adminToken = login.text("accessToken");
            } else {
                Session provisional = loginOk(ADMIN_EMAIL, ADMIN_BOOTSTRAP_PASSWORD);
                Response changed = changePassword(provisional.token(), ADMIN_BOOTSTRAP_PASSWORD, ADMIN_PASSWORD);
                assertThat(changed.status()).as("troca de senha do admin: %s", changed.body()).isEqualTo(200);
                adminToken = changed.text("accessToken");
            }
        }
        return adminToken;
    }

    // ---- Cenários -------------------------------------------------------------------------------

    public static String uniqueEmail(String prefix) {
        return prefix + "-" + UUID.randomUUID().toString().substring(0, 8) + "@empresa.test";
    }

    public Map<String, Object> onboardingRequest(String tradeName, String ownerEmail) {
        Map<String, Object> company = new LinkedHashMap<>();
        company.put("legalName", tradeName + " LTDA");
        company.put("tradeName", tradeName);
        company.put("document", Cnpjs.random());
        company.put("timezone", "America/Sao_Paulo");
        return Map.of(
                "company", company,
                "store", storeRequest(tradeName + " Centro", null),
                "owner", Map.of("fullName", "Proprietário " + tradeName, "email", ownerEmail,
                        "password", PROVISIONAL_PASSWORD));
    }

    public static Map<String, Object> storeRequest(String name, Long version) {
        Map<String, Object> store = new LinkedHashMap<>();
        store.put("name", name);
        store.put("type", "ADEGA");
        if (version != null) {
            store.put("version", version);
        }
        return store;
    }

    public TenantFixture onboard(String tradeName) {
        TenantFixture fixture = onboardOnTrial(tradeName);
        assignEnterprise(fixture.tenantId());
        return fixture;
    }

    /** Trial Basic (1 loja). Use {@link #onboard} quando o cenário precisar de mais lojas. */
    public TenantFixture onboardOnTrial(String tradeName) {
        String ownerEmail = uniqueEmail("dono");
        Response created = post("/api/v1/platform/tenants", adminToken(), onboardingRequest(tradeName, ownerEmail));
        assertThat(created.status()).as("cadastro da empresa: %s", created.body()).isEqualTo(201);
        Session owner = activate(ownerEmail);
        return new TenantFixture(
                UUID.fromString(created.body().path("company").path("id").asText()),
                UUID.fromString(created.body().path("storeId").asText()),
                UUID.fromString(created.body().path("ownerId").asText()),
                ownerEmail, owner.token());
    }

    public Map<String, Object> userRequest(String email, List<String> roles, List<UUID> storeIds,
                                           Map<String, String> overrides) {
        Map<String, Object> user = new LinkedHashMap<>();
        user.put("fullName", "Usuário " + email.substring(0, email.indexOf('@')));
        user.put("email", email);
        user.put("password", PROVISIONAL_PASSWORD);
        user.put("roles", roles);
        user.put("storeIds", new ArrayList<>(storeIds));
        user.put("permissionOverrides", overrides);
        return user;
    }

    public UUID createUser(String token, String email, List<String> roles, List<UUID> storeIds) {
        Response created = post("/api/v1/users", token, userRequest(email, roles, storeIds, Map.of()));
        assertThat(created.status()).as("cadastro do usuário: %s", created.body()).isEqualTo(201);
        return created.id();
    }

    /** Testes de isolamento e estoque precisam de mais de uma loja; o trial Basic só permite 1. */
    private void assignEnterprise(UUID tenantId) {
        Response listed = get("/api/v1/platform/subscriptions", adminToken());
        assertThat(listed.status()).isEqualTo(200);
        UUID subscriptionId = null;
        for (JsonNode row : listed.body()) {
            if (tenantId.toString().equals(row.path("tenantId").asText())) {
                subscriptionId = UUID.fromString(row.path("id").asText());
                break;
            }
        }
        assertThat(subscriptionId).as("assinatura do tenant %s", tenantId).isNotNull();
        Response changed = post("/api/v1/platform/subscriptions/" + subscriptionId + "/change-plan", adminToken(),
                Map.of("planId", "11111111-1111-4111-8111-111111111103", "billingCycle", "MONTHLY"));
        assertThat(changed.status()).as("upgrade Enterprise: %s", changed.body()).isEqualTo(200);
    }

    public UUID createStore(String token, String name) {
        Response created = post("/api/v1/stores", token, storeRequest(name, null));
        assertThat(created.status()).as("cadastro da loja: %s", created.body()).isEqualTo(201);
        return created.id();
    }

    // ---- Auxiliares -----------------------------------------------------------------------------

    private static Map<String, String> cookie(String refreshCookie) {
        return refreshCookie == null ? Map.of() : Map.of(HttpHeaders.COOKIE, REFRESH_COOKIE + "=" + refreshCookie);
    }

    private JsonNode parse(String body) {
        if (body == null || body.isBlank()) {
            return json.nullNode();
        }
        try {
            return json.readTree(body);
        } catch (Exception ex) {
            throw new IllegalStateException("Resposta não é JSON: " + body, ex);
        }
    }
}
