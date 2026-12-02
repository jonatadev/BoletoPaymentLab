package org.example.samplemicroservice.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.request;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.nimbusds.jwt.SignedJWT;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.file.Path;
import java.time.Duration;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.containers.wait.strategy.Wait;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.utility.MountableFile;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

/** SEC-S05 of specs/oauth2-authorization-tests.md, against the versioned realm. */
@Testcontainers
@SpringBootTest(properties = {"BPL_OPENAPI_ENABLED=false", "bpl.expiry.enabled=false"})
@AutoConfigureMockMvc
class KeycloakRealmTests {
    private static final String REALM_FILE = "boleto-lab-realm.json";
    private static final String BOLETOS = "/api/v1/boletos";
    private static final String BOLETO = BOLETOS + "/" + UUID.randomUUID();
    private static final String REPLAY = "/api/v1/ops/kafka/replays/" + UUID.randomUUID();
    private static final String ADMIN = "integration-admin";
    private static final String ADMIN_PASSWORD = UUID.randomUUID().toString();

    @Container
    static final GenericContainer<?> KEYCLOAK =
            new GenericContainer<>("quay.io/keycloak/keycloak:26.8.2")
                    .withCommand("start-dev", "--import-realm")
                    .withEnv("KC_BOOTSTRAP_ADMIN_USERNAME", ADMIN)
                    .withEnv("KC_BOOTSTRAP_ADMIN_PASSWORD", ADMIN_PASSWORD)
                    .withCopyFileToContainer(
                            MountableFile.forHostPath("infra/keycloak/" + REALM_FILE),
                            "/opt/keycloak/data/import/" + REALM_FILE)
                    .withExposedPorts(8080)
                    .waitingFor(
                            Wait.forHttp("/realms/boleto-lab").forPort(8080).withStartupTimeout(Duration.ofMinutes(3)));

    private final HttpClient http = HttpClient.newHttpClient();
    @Autowired private MockMvc mvc;
    @Autowired private ObjectMapper json;

    record Call(HttpMethod method, String path) {}

    record RealmClient(String id, Set<String> scopes, Call allowed, Call denied) {
        @Override
        public String toString() {
            return id;
        }
    }

    static Stream<RealmClient> clients() {
        var issue = new Call(HttpMethod.POST, BOLETOS);
        var list = new Call(HttpMethod.GET, BOLETOS);
        var pay = new Call(HttpMethod.POST, BOLETO + "/payments");
        var replay = new Call(HttpMethod.GET, REPLAY);
        var metrics = new Call(HttpMethod.GET, "/actuator/metrics");
        return Stream.of(
                new RealmClient("boleto-issuer", Set.of("boletos:issue", "boletos:read"), issue, pay),
                new RealmClient("boleto-reader", Set.of("boletos:read", "boletos:list"), list, issue),
                new RealmClient(
                        "boleto-operator", Set.of("boletos:pay", "boletos:cancel", "boletos:audit"), pay, issue),
                new RealmClient("boleto-replay-operator", Set.of("ops:kafka-replay"), replay, list),
                new RealmClient("boleto-metrics", Set.of("ops:metrics"), metrics, list));
    }

    @DynamicPropertySource
    static void keycloak(DynamicPropertyRegistry properties) {
        properties.add("bpl.security.issuer", () -> url("/realms/boleto-lab"));
        properties.add("bpl.security.jwks", () -> url("/realms/boleto-lab/protocol/openid-connect/certs"));
        properties.add("bpl.security.audience", () -> "boleto-api");
    }

    @ParameterizedTest
    @MethodSource("clients")
    void shouldIssueAndEnforceOnlyTheDocumentedScopes(RealmClient client) throws Exception {
        String token = clientToken(client.id());
        var claims = SignedJWT.parse(token).getJWTClaimsSet();

        assertThat(claims.getAudience()).containsExactly("boleto-api");
        assertThat(claims.getStringClaim("scope").split(" ")).containsExactlyInAnyOrderElementsOf(client.scopes());
        // Synthetic identifiers and empty bodies may yield 400 or 404 after authorization.
        assertThat(statusOf(client.allowed(), token)).isNotIn(401, 403).isLessThan(500);
        assertThat(statusOf(client.denied(), token)).isEqualTo(403);
    }

    @Test
    void shouldCoverEveryClientDeclaredInTheRealm() throws Exception {
        var declared = new HashSet<String>();
        for (JsonNode client : json.readTree(Path.of("infra/keycloak", REALM_FILE)).path("clients")) {
            declared.add(client.path("clientId").stringValue());
        }

        assertThat(clients().map(RealmClient::id)).containsExactlyInAnyOrderElementsOf(declared);
    }

    @Test
    void shouldRejectTokensFromAnotherRealm() throws Exception {
        mvc.perform(get(BOLETOS).header("Authorization", "Bearer " + adminToken()))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("UNAUTHORIZED"));
    }

    private int statusOf(Call call, String token) throws Exception {
        var request = request(call.method(), call.path()).header("Authorization", "Bearer " + token);
        if (call.method() != HttpMethod.GET) {
            request.contentType(MediaType.APPLICATION_JSON).content("{}");
        }
        return mvc.perform(request).andReturn().getResponse().getStatus();
    }

    /** Keycloak generates the client secrets during the import because the realm file has none. */
    private String clientToken(String clientId) throws Exception {
        String admin = adminToken();
        String internalId =
                adminGet("/admin/realms/boleto-lab/clients?clientId=" + clientId, admin)
                        .get(0)
                        .path("id")
                        .stringValue();
        String secret =
                adminGet("/admin/realms/boleto-lab/clients/" + internalId + "/client-secret", admin)
                        .path("value")
                        .stringValue();
        return token(
                "boleto-lab",
                Map.of("grant_type", "client_credentials", "client_id", clientId, "client_secret", secret));
    }

    private String adminToken() throws Exception {
        return token(
                "master",
                Map.of(
                        "grant_type",
                        "password",
                        "client_id",
                        "admin-cli",
                        "username",
                        ADMIN,
                        "password",
                        ADMIN_PASSWORD));
    }

    private String token(String realm, Map<String, String> form) throws Exception {
        List<String> fields = form.entrySet().stream().map(field -> field.getKey() + "=" + field.getValue()).toList();
        var request =
                HttpRequest.newBuilder(URI.create(url("/realms/" + realm + "/protocol/openid-connect/token")))
                        .timeout(Duration.ofSeconds(15))
                        .header("Content-Type", MediaType.APPLICATION_FORM_URLENCODED_VALUE)
                        .POST(HttpRequest.BodyPublishers.ofString(String.join("&", fields)))
                        .build();
        return send(request).path("access_token").stringValue();
    }

    private JsonNode adminGet(String path, String token) throws Exception {
        return send(
                HttpRequest.newBuilder(URI.create(url(path)))
                        .timeout(Duration.ofSeconds(15))
                        .header("Authorization", "Bearer " + token)
                        .GET()
                        .build());
    }

    private JsonNode send(HttpRequest request) throws Exception {
        var response = http.send(request, HttpResponse.BodyHandlers.ofString());
        // Report only the path and status: bodies carry tokens and secrets.
        assertThat(response.statusCode()).as(request.uri().getPath()).isEqualTo(200);
        return json.readTree(response.body());
    }

    private static String url(String path) {
        return "http://" + KEYCLOAK.getHost() + ":" + KEYCLOAK.getMappedPort(8080) + path;
    }
}
