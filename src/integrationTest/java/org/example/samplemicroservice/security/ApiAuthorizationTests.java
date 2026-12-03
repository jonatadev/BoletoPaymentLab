package org.example.samplemicroservice.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.request;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.nimbusds.jwt.PlainJWT;
import java.time.Instant;
import java.util.Date;
import java.util.UUID;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import org.example.samplemicroservice.boleto.IntegrationIdentity;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.MethodSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

/** SEC-S01 to SEC-S03 of specs/oauth2-authorization-tests.md. */
@SpringBootTest(properties = {"BPL_OPENAPI_ENABLED=false", "bpl.expiry.enabled=false"})
@AutoConfigureMockMvc
class ApiAuthorizationTests {
    private static final String AUDIENCE = "boleto-api";
    private static final String BOLETOS = "/api/v1/boletos";
    private static final String BOLETO = BOLETOS + "/" + UUID.randomUUID();
    private static final String REPLAY = "/api/v1/ops/kafka/replays/" + UUID.randomUUID();
    private static IntegrationIdentity identity;

    @Autowired private MockMvc mvc;

    record Route(HttpMethod method, String path, String scope) {}

    static Stream<Route> routes() {
        return Stream.of(
                new Route(HttpMethod.POST, BOLETOS, "boletos:issue"),
                new Route(HttpMethod.POST, BOLETOS + "/pdf", "boletos:issue"),
                new Route(HttpMethod.GET, BOLETOS, "boletos:list"),
                new Route(HttpMethod.GET, BOLETO, "boletos:read"),
                new Route(HttpMethod.GET, BOLETO + "/pdf", "boletos:read"),
                new Route(HttpMethod.POST, BOLETO + "/payments", "boletos:pay"),
                new Route(HttpMethod.POST, BOLETO + "/cancellations", "boletos:cancel"),
                new Route(HttpMethod.GET, BOLETO + "/history", "boletos:audit"),
                new Route(HttpMethod.GET, BOLETO + "/revisions", "boletos:audit"),
                new Route(HttpMethod.GET, BOLETO + "/revisions/1", "boletos:audit"),
                new Route(HttpMethod.GET, BOLETO + "/revisions/compare?from=1&to=2", "boletos:audit"),
                new Route(HttpMethod.GET, REPLAY, "ops:kafka-replay"),
                new Route(HttpMethod.PUT, REPLAY, "ops:kafka-replay"),
                new Route(HttpMethod.GET, "/actuator/metrics", "ops:metrics"),
                new Route(HttpMethod.GET, "/actuator/metrics/jvm.memory.used", "ops:metrics"),
                new Route(HttpMethod.GET, "/actuator/prometheus", "ops:metrics"));
    }

    enum InvalidToken {
        MALFORMED,
        WRONG_ISSUER,
        WRONG_AUDIENCE,
        MISSING_AUDIENCE,
        EXPIRED,
        MISSING_EXPIRATION,
        NOT_YET_VALID,
        UNKNOWN_KEY,
        UNSIGNED
    }

    @DynamicPropertySource
    static void identity(DynamicPropertyRegistry properties) throws Exception {
        identity = new IntegrationIdentity();
        properties.add("bpl.security.issuer", () -> IntegrationIdentity.ISSUER);
        properties.add("bpl.security.jwks", () -> identity.url() + "/jwks");
        properties.add("bpl.security.audience", () -> AUDIENCE);
    }

    @AfterAll
    static void stopIdentity() {
        if (identity != null) {
            identity.close();
        }
    }

    @ParameterizedTest
    @MethodSource("routes")
    void shouldRequireAToken(Route route) throws Exception {
        assertUnauthorized(call(route.method(), route.path(), null));
    }

    @ParameterizedTest
    @MethodSource("routes")
    void shouldRejectEveryOtherScope(Route route) throws Exception {
        String others = scopesExcept(route.scope());

        assertForbidden(call(route.method(), route.path(), identity.token(others, AUDIENCE)));
    }

    @ParameterizedTest
    @MethodSource("routes")
    void shouldAcceptTheRequiredScopeAlone(Route route) throws Exception {
        int status =
                call(route.method(), route.path(), identity.token(route.scope(), AUDIENCE))
                        .andReturn()
                        .getResponse()
                        .getStatus();

        // Synthetic identifiers and empty bodies may yield 400 or 404 after authorization.
        assertThat(status).isNotIn(401, 403).isLessThan(500);
    }

    @ParameterizedTest
    @EnumSource(InvalidToken.class)
    void shouldRejectInvalidTokens(InvalidToken invalid) throws Exception {
        assertUnauthorized(call(HttpMethod.GET, BOLETOS, invalidToken(invalid)));
    }

    @Test
    void shouldAcceptTheTokenThatInvalidCasesAreDerivedFrom() throws Exception {
        String valid = identity.sign(IntegrationIdentity.claims("boletos:list", AUDIENCE).build());

        call(HttpMethod.GET, BOLETOS, valid).andExpect(status().isOk());
    }

    @ParameterizedTest
    @CsvSource({
        "GET, /api/v1/unknown",
        "DELETE, /api/v1/boletos",
        "PUT, /api/v1/boletos/00000000-0000-0000-0000-000000000001",
        "DELETE, /api/v1/boletos/00000000-0000-0000-0000-000000000001",
        "GET, /api/v1/boletos/00000000-0000-0000-0000-000000000001/payments",
        "POST, /api/v1/ops/kafka/replays/00000000-0000-0000-0000-000000000001",
        "GET, /actuator/env",
        "GET, /h2-console"
    })
    void shouldDenyUndeclaredRoutesWithEveryScope(String method, String path) throws Exception {
        assertForbidden(call(HttpMethod.valueOf(method), path, identity.token(scopesExcept(""), AUDIENCE)));
    }

    private String invalidToken(InvalidToken invalid) throws Exception {
        var claims = IntegrationIdentity.claims("boletos:list", AUDIENCE);
        // Spring Security tolerates 60 seconds of clock skew.
        return switch (invalid) {
            case MALFORMED -> "not-a-jwt";
            case WRONG_ISSUER -> identity.sign(claims.issuer("http://other-issuer.example.test").build());
            case WRONG_AUDIENCE -> identity.sign(claims.audience("boleto-analytics-mcp").build());
            case MISSING_AUDIENCE -> identity.sign(claims.audience((String) null).build());
            case EXPIRED -> identity.sign(claims.expirationTime(secondsFromNow(-300)).build());
            case MISSING_EXPIRATION -> identity.sign(claims.expirationTime(null).build());
            case NOT_YET_VALID ->
                    identity.sign(
                            claims.notBeforeTime(secondsFromNow(300)).expirationTime(secondsFromNow(600)).build());
            case UNKNOWN_KEY -> identity.signWithUnknownKey(claims.build());
            case UNSIGNED -> new PlainJWT(claims.build()).serialize();
        };
    }

    private static Date secondsFromNow(long seconds) {
        return Date.from(Instant.now().plusSeconds(seconds));
    }

    private static String scopesExcept(String excluded) {
        return routes().map(Route::scope)
                .distinct()
                .filter(scope -> !scope.equals(excluded))
                .collect(Collectors.joining(" "));
    }

    private ResultActions call(HttpMethod method, String path, String token) throws Exception {
        var request = request(method, path);
        if (method != HttpMethod.GET) {
            request.contentType(MediaType.APPLICATION_JSON).content("{}");
        }
        if (token != null) {
            request.header("Authorization", "Bearer " + token);
        }
        return mvc.perform(request);
    }

    private static void assertUnauthorized(ResultActions result) throws Exception {
        assertProblem(result, 401, "UNAUTHORIZED", "Bearer");
    }

    private static void assertForbidden(ResultActions result) throws Exception {
        assertProblem(result, 403, "FORBIDDEN", "Bearer error=\"insufficient_scope\"");
    }

    private static void assertProblem(ResultActions result, int status, String code, String challenge)
            throws Exception {
        result.andExpect(status().is(status))
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(header().string("WWW-Authenticate", challenge))
                .andExpect(jsonPath("$.status").value(status))
                .andExpect(jsonPath("$.code").value(code));
        assertThat(result.andReturn().getRequest().getSession(false)).isNull();
    }
}
