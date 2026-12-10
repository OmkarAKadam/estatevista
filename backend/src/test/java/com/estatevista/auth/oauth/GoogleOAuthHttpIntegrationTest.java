package com.estatevista.auth.oauth;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.URI;
import java.net.URLDecoder;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Arrays;
import java.util.Date;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

import com.estatevista.security.RateLimitService;
import com.nimbusds.jose.JOSEException;
import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.JWSHeader;
import com.nimbusds.jose.crypto.RSASSASigner;
import com.nimbusds.jose.jwk.JWKSet;
import com.nimbusds.jose.jwk.RSAKey;
import com.nimbusds.jose.jwk.gen.RSAKeyGenerator;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.SignedJWT;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.client.registration.ClientRegistration;
import org.springframework.security.oauth2.client.registration.ClientRegistrationRepository;
import org.springframework.security.oauth2.client.registration.InMemoryClientRegistrationRepository;
import org.springframework.security.oauth2.core.endpoint.OAuth2AuthorizationRequest;
import org.springframework.session.Session;
import org.springframework.session.SessionRepository;
import org.springframework.session.jdbc.JdbcIndexedSessionRepository;
import org.springframework.test.context.ActiveProfiles;

/** Real HTTP, JDBC sessions and Spring OIDC validation with a local signed-token issuer. */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = {
        "app.auth.google.enabled=true", "app.auth.google.client-id=estatevista-test-client",
        "app.auth.google.client-secret=oidc-test-fixture",
        "app.auth.google.public-base-url=https://oauth-callback.example.test",
        "app.rate-limit.login.max-attempts=8"
})
@ActiveProfiles("test")
@EnabledIfEnvironmentVariable(named = "TEST_DB_URL", matches = ".+")
class GoogleOAuthHttpIntegrationTest {
    private static final String PASSWORD = "Fixture!Password938";
    private static final String LOGIN_ERROR = "/login.html?oauthError=";
    private static final String LINK_RESULT = "/dashboard/profile.html?googleLink=";
    private static final String SIGN_IN = "/oauth2/authorization/google";
    private static final String LINK_START = "/api/v1/auth/oauth/google/link/start";
    private static final String ME = "/api/v1/auth/me";
    private static final String ORIGIN = "http://localhost:5500";
    private static final String PROVIDER_ACCESS_TOKEN = "synthetic-access-token-never-persist";

    @LocalServerPort int port;
    @Autowired JdbcTemplate jdbc;
    @Autowired PasswordEncoder passwordEncoder;
    @Autowired RateLimitService limiter;
    @Autowired Issuer issuer;
    @Autowired JdbcIndexedSessionRepository sessions;
    private final HttpClient http = HttpClient.newHttpClient();

    @BeforeEach
    void resetCallbackBucket() {
        limiter.reset(RateLimitService.SCOPE_LOGIN, "google-callback|127.0.0.1");
    }

    @Test
    void registersBuyerRotatesSessionAndRejectsLocalPasswordAndReplay() throws Exception {
        var browser = new Browser();
        assertThat(browser.get("/api/v1/auth/oauth/google/status").body()).contains("\"enabled\":true");
        String csrf = browser.csrf();
        String oldCookie = browser.cookie;
        var claims = Claims.fresh();
        var flow = browser.begin(SIGN_IN + "?next=https://untrusted.example.test");
        assertThat(flow).containsEntry("redirect_uri", "https://oauth-callback.example.test/login/oauth2/code/google")
                .containsEntry("code_challenge_method", "S256").containsKeys("state", "nonce", "code_challenge");
        String callback = issuer.callback(flow, claims);
        redirect(browser.get(callback), "/dashboard/profile.html?google=registered");
        assertThat(browser.cookie).isNotEqualTo(oldCookie);
        assertThat(browser.csrf()).isNotEqualTo(csrf);
        assertThat(browser.get(ME).body()).contains(claims.email(), "\"role\":\"BUYER\"");
        assertThat(new Browser(oldCookie).get(ME).statusCode()).isEqualTo(401);
        redirect(browser.get(callback), LOGIN_ERROR + "failed");
        assertThat(browser.get(ME).body()).contains(claims.email());
        assertThat(jdbc.queryForObject("select password_hash from users where email = ?", String.class, claims.email()))
                .isNull();
        assertThat(jdbc.queryForObject("""
                select count(*) from audit_logs a join users u on a.actor_id = u.id
                where u.email = ? and a.action = 'AUTH_GOOGLE_REGISTERED'
                """, Integer.class, claims.email())).isEqualTo(1);
        var passwordAttempt = new Browser();
        assertThat(passwordAttempt.post("/api/v1/auth/login", loginBody(claims.email()), passwordAttempt.csrf())
                .statusCode()).isEqualTo(401);
        assertThat(jdbc.queryForObject("""
                select count(*) from spring_session_attributes where attribute_name like '%AUTHORIZED_CLIENT%'
                   or position(convert_to(?, 'UTF8') in attribute_bytes) > 0
                """, Integer.class, PROVIDER_ACCESS_TOKEN)).isZero();
    }

    @Test
    void stateSessionNonceAndVerifiedEmailAreRequired() throws Exception {
        var owner = new Browser();
        var other = new Browser();
        var claims = Claims.fresh();
        var flow = owner.begin(SIGN_IN);
        String callback = issuer.callback(flow, claims);
        redirect(other.get(callback), LOGIN_ERROR + "failed");
        assertThat(issuer.exchanges.containsKey(params(callback).get("code"))).isTrue();
        var wrongNonce = new HashMap<>(flow);
        wrongNonce.put("nonce", "different-nonce");
        redirect(owner.get(issuer.callback(wrongNonce, claims)), LOGIN_ERROR + "failed");
        var unverified = new Claims(claims.subject(), claims.email(), false);
        redirect(owner.get(issuer.callback(owner.begin(SIGN_IN), unverified)), LOGIN_ERROR + "failed");
        assertThat(owner.get(ME).statusCode()).isEqualTo(401);
        assertThat(jdbc.queryForObject("select count(*) from users where email = ?", Integer.class, claims.email()))
                .isZero();
    }

    @Test
    void linkingRequiresCsrfAndPasswordAndRotatesOnlyAfterSuccessfulLink() throws Exception {
        var browser = new Browser();
        var claims = Claims.fresh();
        UUID account = localUser(claims.email(), "BUYER", "ACTIVE");
        browser.login(claims.email());
        var csrf = browser.csrf();
        var original = browser.cookie;
        assertThat(browser.post(LINK_START, passwordBody(PASSWORD), null).statusCode()).isEqualTo(403);
        assertThat(browser.post(LINK_START, passwordBody("wrong"), csrf).statusCode()).isEqualTo(422);

        redirect(browser.get(issuer.callback(browser.begin(SIGN_IN), claims)), LOGIN_ERROR + "conflict");
        assertThat(browser.get(ME).body()).contains(account.toString());
        assertThat(browser.cookie).isEqualTo(original);

        assertThat(browser.post(LINK_START, passwordBody(PASSWORD), csrf).statusCode()).isEqualTo(200);
        var flow = browser.begin(SIGN_IN + "?link");
        redirect(browser.get(GoogleOAuthConstants.CALLBACK_PATH + "?error=access_denied&state="
                + encode(flow.get("state"))), LINK_RESULT + "failed");
        assertThat(browser.get(ME).body()).contains(account.toString());
        assertThat(browser.cookie).isEqualTo(original);

        assertThat(browser.post(LINK_START, passwordBody(PASSWORD), csrf).statusCode()).isEqualTo(200);
        String callback = issuer.callback(browser.begin(SIGN_IN + "?link"), claims);
        redirect(browser.get(callback), LINK_RESULT + "success");
        assertThat(browser.cookie).isNotEqualTo(original);
        assertThat(browser.csrf()).isNotEqualTo(csrf);
        assertThat(new Browser(original).get(ME).statusCode()).isEqualTo(401);
        redirect(browser.get(callback), LOGIN_ERROR + "failed");
        assertThat(browser.get(ME).body()).contains(account.toString());
        assertThat(jdbc.queryForObject("select user_id from user_external_identities where provider_subject = ?",
                UUID.class, claims.subject())).isEqualTo(account);
    }

    @Test
    void rejectsWrongAccountInLinkSession() throws Exception {
        var browser = new Browser();
        var other = new Browser();
        var claims = Claims.fresh();
        String firstEmail = "stage31-" + UUID.randomUUID() + "@example.test";
        String otherEmail = "stage31-" + UUID.randomUUID() + "@example.test";
        localUser(firstEmail, "BUYER", "ACTIVE");
        localUser(otherEmail, "BUYER", "ACTIVE");
        browser.login(firstEmail);
        other.login(otherEmail);
        assertThat(browser.post(LINK_START, passwordBody(PASSWORD), browser.csrf()).statusCode()).isEqualTo(200);
        var flow = browser.begin(SIGN_IN + "?link");
        var callback = issuer.callback(flow, claims);
        redirect(other.get(callback), LOGIN_ERROR + "failed");
        assertThat(other.get(ME).body()).contains(otherEmail);
        // Plant the request in the other valid session and align its session binding.
        // The original account embedded in the intent must still prevent linking.
        copyWithDifferentSession(sessions, sessionId(userId(firstEmail)), sessionId(userId(otherEmail)));
        redirect(other.get(callback), LINK_RESULT + "failed");
        assertThat(other.get(ME).body()).contains(otherEmail);
        assertThat(issuer.exchanges.containsKey(params(callback).get("code"))).isTrue();
        assertThat(jdbc.queryForObject("select count(*) from user_external_identities where provider_subject = ?",
                Integer.class, claims.subject())).isZero();
    }

    @Test
    void linkedSuspendedAndPrivilegedAccountsCannotSignInOrLink() throws Exception {
        var browser = new Browser();
        for (String role : new String[] {"BUYER", "AGENT", "ADMIN"}) {
            var claims = Claims.fresh();
            UUID user = localUser(claims.email(), role, "BUYER".equals(role) ? "SUSPENDED" : "ACTIVE");
            if (!"BUYER".equals(role)) {
                browser.login(claims.email());
                assertThat(browser.post(LINK_START, passwordBody(PASSWORD), browser.csrf()).statusCode()).isEqualTo(403);
            }
            jdbc.update("""
                    insert into user_external_identities (id, user_id, provider, provider_subject)
                    values (?, ?, 'GOOGLE', ?)
                    """, UUID.randomUUID(), user, claims.subject());
            var anonymous = new Browser();
            redirect(anonymous.get(issuer.callback(anonymous.begin(SIGN_IN), claims)),
                    LOGIN_ERROR + ("BUYER".equals(role) ? "failed" : "not_allowed"));
            assertThat(anonymous.get(ME).statusCode()).isEqualTo(401);
        }
    }

    @Test
    void expiredLinkRequestIsConsumedBeforeExchangeAndPreservesLocalAccount() throws Exception {
        var browser = new Browser();
        String email = "stage31-" + UUID.randomUUID() + "@example.test";
        var user = localUser(email, "BUYER", "ACTIVE");
        browser.login(email);
        assertThat(browser.post(LINK_START, passwordBody(PASSWORD), browser.csrf()).statusCode()).isEqualTo(200);
        String callback = issuer.callback(browser.begin(SIGN_IN + "?link"), Claims.fresh());
        expireAuthorization(sessions, sessionId(user));
        redirect(browser.get(callback), LINK_RESULT + "expired");
        assertThat(issuer.exchanges.containsKey(params(callback).get("code"))).isTrue();
        redirect(browser.get(callback), LOGIN_ERROR + "failed");
        assertThat(browser.get(ME).body()).contains(email);
    }

    private String sessionId(UUID user) {
        return jdbc.queryForObject("select session_id from spring_session where principal_name = ?",
                String.class, user.toString());
    }

    private static <S extends Session> void copyWithDifferentSession(SessionRepository<S> sessions,
            String originalId, String substitutedId) {
        S original = sessions.findById(originalId);
        S substitute = sessions.findById(substitutedId);
        String attribute = authorizationAttribute(original);
        OAuth2AuthorizationRequest request = original.getAttribute(attribute);
        substitute.setAttribute(attribute, OAuth2AuthorizationRequest.from(request).attributes(attributes ->
                attributes.replaceAll((key, value) -> value instanceof GoogleOAuthAuthorizationRequests.LinkIntent link
                        ? new GoogleOAuthAuthorizationRequests.LinkIntent(link.userId(), link.revision(),
                                substitutedId, link.expiresAt()) : value)).build());
        sessions.save(substitute);
    }

    private static <S extends Session> void expireAuthorization(SessionRepository<S> sessions, String sessionId) {
        S session = sessions.findById(sessionId);
        String attribute = authorizationAttribute(session);
        OAuth2AuthorizationRequest request = session.getAttribute(attribute);
        session.setAttribute(attribute, OAuth2AuthorizationRequest.from(request)
                .attributes(attributes -> attributes.replaceAll((key, value) ->
                        value instanceof Instant ? Instant.EPOCH : value)).build());
        sessions.save(session);
    }

    private static String authorizationAttribute(Session session) {
        return session.getAttributeNames().stream()
                .filter(name -> session.getAttribute(name) instanceof OAuth2AuthorizationRequest)
                .findFirst().orElseThrow();
    }

    @Test
    void rateLimitsProviderCallbacksAndPasswordConfirmationBeforeWork() throws Exception {
        var browser = new Browser();
        String email = "stage31-" + UUID.randomUUID() + "@example.test";
        localUser(email, "BUYER", "ACTIVE");
        browser.login(email);
        String csrf = browser.csrf();
        for (int attempt = 0; attempt < 8; attempt++) {
            assertThat(browser.post(LINK_START, passwordBody("wrong"), csrf).statusCode()).isEqualTo(422);
        }
        var linkLimited = browser.post(LINK_START, passwordBody(PASSWORD), csrf);
        assertThat(linkLimited.statusCode()).isEqualTo(429);
        assertThat(linkLimited.headers().firstValue("Retry-After")).isPresent();
        for (int attempt = 0; attempt < 8; attempt++) {
            redirect(browser.get(GoogleOAuthConstants.CALLBACK_PATH + "?error=access_denied&state=invalid"),
                    LOGIN_ERROR + "failed");
        }
        String callback = issuer.callback(browser.begin(SIGN_IN), Claims.fresh());
        var callbackLimited = browser.get(callback);
        assertThat(callbackLimited.statusCode()).isEqualTo(429);
        assertThat(callbackLimited.headers().firstValue("Retry-After")).isPresent();
        assertThat(issuer.exchanges.containsKey(params(callback).get("code"))).isTrue();
        assertThat(browser.get(ME).body()).contains(email);
    }

    private UUID localUser(String email, String role, String status) {
        UUID id = UUID.randomUUID();
        jdbc.update("""
                insert into users (id, role_id, first_name, last_name, email, password_hash, account_status)
                select ?, id, 'Fixture', 'Buyer', ?, ?, ? from roles where name = ?
                """, id, email, passwordEncoder.encode(PASSWORD), status, role);
        return id;
    }

    private UUID userId(String email) {
        return jdbc.queryForObject("select id from users where email = ?", UUID.class, email);
    }

    private static String loginBody(String email) {
        return "{\"email\":\"" + email + "\",\"password\":\"" + PASSWORD + "\"}";
    }

    private static String passwordBody(String password) {
        return "{\"currentPassword\":\"" + password + "\"}";
    }

    private static void redirect(HttpResponse<String> response, String destination) {
        assertThat(response.statusCode()).isEqualTo(302);
        assertThat(response.headers().firstValue("Location").orElseThrow()).endsWith(destination);
    }

    private static String encode(String value) {
        return URLEncoder.encode(value, StandardCharsets.UTF_8);
    }

    private static Map<String, String> params(String uri) {
        Map<String, String> result = new HashMap<>();
        Arrays.stream(URI.create(uri).getRawQuery().split("&")).forEach(part -> {
            var fields = part.split("=", 2);
            result.put(fields[0], fields.length == 2 ? URLDecoder.decode(fields[1], StandardCharsets.UTF_8) : "");
        });
        return result;
    }

    private final class Browser {
        private String cookie;

        Browser() {}

        Browser(String cookie) { this.cookie = cookie; }

        HttpResponse<String> get(String path) throws Exception {
            return send(request(path).GET());
        }

        HttpResponse<String> post(String path, String body, String csrf) throws Exception {
            var request = request(path).header("Origin", ORIGIN).header("Content-Type", "application/json");
            if (csrf != null) request.header("X-CSRF-TOKEN", csrf);
            return send(request.POST(HttpRequest.BodyPublishers.ofString(body)));
        }

        void login(String email) throws Exception {
            assertThat(post("/api/v1/auth/login", loginBody(email), csrf()).statusCode()).isEqualTo(200);
        }

        String csrf() throws Exception {
            return get("/api/v1/auth/csrf").headers().firstValue("X-CSRF-TOKEN").orElseThrow();
        }

        Map<String, String> begin(String path) throws Exception {
            var response = get(path);
            assertThat(response.statusCode()).isEqualTo(302);
            var location = response.headers().firstValue("Location").orElseThrow();
            assertThat(location).startsWith(issuer.origin() + "/authorize?");
            return params(location);
        }

        private HttpRequest.Builder request(String path) {
            var request = HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + port + path));
            if (cookie != null) request.header("Cookie", cookie);
            return request;
        }

        private HttpResponse<String> send(HttpRequest.Builder request) throws Exception {
            var response = http.send(request.build(), HttpResponse.BodyHandlers.ofString());
            response.headers().allValues("Set-Cookie").stream().filter(value -> value.startsWith("EV_SESSION="))
                    .findFirst().ifPresent(value -> cookie = value.split(";", 2)[0]);
            return response;
        }
    }

    record Claims(String subject, String email, boolean verified) {
        static Claims fresh() {
            return new Claims(UUID.randomUUID().toString(), "stage31-" + UUID.randomUUID() + "@example.test", true);
        }
    }

    @TestConfiguration
    static class ControlledProvider {
        @Bean(destroyMethod = "close")
        Issuer issuer() throws Exception { return new Issuer(); }

        @Bean
        @Primary
        ClientRegistrationRepository controlledRegistrations(
                @Qualifier("googleClientRegistrationRepository") ClientRegistrationRepository original, Issuer issuer) {
            var production = original.findByRegistrationId("google");
            var registration = ClientRegistration.withClientRegistration(production)
                    .authorizationUri(issuer.origin() + "/authorize")
                    .tokenUri(issuer.origin() + "/token")
                    .jwkSetUri(issuer.origin() + "/keys")
                    .issuerUri(issuer.origin())
                    .userInfoUri("")
                    .build();
            return new InMemoryClientRegistrationRepository(registration);
        }
    }

    static final class Issuer implements AutoCloseable {
        record Exchange(Map<String, String> flow, Claims claims) {}

        private final HttpServer server;
        private final RSAKey key;
        private final Map<String, Exchange> exchanges = new ConcurrentHashMap<>();

        Issuer() throws IOException, JOSEException {
            key = new RSAKeyGenerator(2048).keyID("stage31-test-key").generate();
            server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
            server.createContext("/keys", request -> json(request, 200, new JWKSet(key.toPublicJWK()).toString()));
            server.createContext("/token", this::token);
            server.start();
        }

        String origin() { return "http://127.0.0.1:" + server.getAddress().getPort(); }

        String callback(Map<String, String> flow, Claims claims) {
            String code = "code-" + UUID.randomUUID();
            exchanges.put(code, new Exchange(flow, claims));
            return GoogleOAuthConstants.CALLBACK_PATH + "?code=" + code + "&state=" + encode(flow.get("state"));
        }

        private void token(HttpExchange request) throws IOException {
            var body = params("/?" + new String(request.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
            var exchange = exchanges.remove(body.get("code"));
            if (exchange == null || !exchange.flow().get("redirect_uri").equals(body.get("redirect_uri"))
                    || !expectedChallenge(body.get("code_verifier")).equals(exchange.flow().get("code_challenge"))
                    || request.getRequestHeaders().getFirst("Authorization") == null) {
                json(request, 400, "{\"error\":\"invalid_grant\"}");
                return;
            }
            var claims = exchange.claims();
            var now = Instant.now();
            var jwt = new SignedJWT(new JWSHeader.Builder(JWSAlgorithm.RS256).keyID(key.getKeyID()).build(),
                    new JWTClaimsSet.Builder().subject(claims.subject()).issuer(origin())
                            .audience(exchange.flow().get("client_id")).issueTime(Date.from(now))
                            .expirationTime(Date.from(now.plusSeconds(90))).claim("nonce", exchange.flow().get("nonce"))
                            .claim("email", claims.email()).claim("email_verified", claims.verified())
                            .claim("given_name", "Fixture").claim("family_name", "Buyer").build());
            try {
                jwt.sign(new RSASSASigner(key));
                json(request, 200, """
                        {"access_token":"%s","token_type":"Bearer","expires_in":60,"id_token":"%s"}
                        """.formatted(PROVIDER_ACCESS_TOKEN, jwt.serialize()));
            } catch (JOSEException exception) {
                json(request, 500, "{\"error\":\"server_error\"}");
            }
        }

        private static String expectedChallenge(String verifier) {
            if (verifier == null) return "";
            try {
                byte[] hash = java.security.MessageDigest.getInstance("SHA-256")
                        .digest(verifier.getBytes(StandardCharsets.US_ASCII));
                return java.util.Base64.getUrlEncoder().withoutPadding().encodeToString(hash);
            } catch (java.security.NoSuchAlgorithmException exception) {
                throw new IllegalStateException(exception);
            }
        }

        private static void json(HttpExchange request, int code, String body) throws IOException {
            byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
            request.getResponseHeaders().set("Content-Type", "application/json");
            try (request) {
                request.sendResponseHeaders(code, bytes.length);
                request.getResponseBody().write(bytes);
            }
        }

        @Override
        public void close() { server.stop(0); }
    }
}
