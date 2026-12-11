package com.senac.estoque.integration;

import tools.jackson.databind.JsonNode;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.resttestclient.autoconfigure.AutoConfigureTestRestTemplate;
import org.springframework.boot.resttestclient.TestRestTemplate;
import org.springframework.core.env.Environment;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@AutoConfigureTestRestTemplate
@ActiveProfiles("local")
class JwtCookieSecurityTest {
    private static final String DB = "jdbc:h2:mem:teste-cookie-auth;DB_CLOSE_DELAY=-1;DB_CLOSE_ON_EXIT=FALSE";
    private static final String EMAIL = "cookie-admin@example.test";
    private static final String PASSWORD = "Cookie-security-admin-123!";

    @DynamicPropertySource
    static void database(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", () -> DB);
        registry.add("spring.datasource.username", () -> "sa");
        registry.add("spring.datasource.password", () -> "");
        registry.add("spring.datasource.driver-class-name", () -> "org.h2.Driver");
        registry.add("spring.jpa.hibernate.ddl-auto", () -> "create-drop");
        registry.add("ADMIN_EMAIL", () -> EMAIL);
        registry.add("ADMIN_PASSWORD", () -> PASSWORD);
    }

    @Autowired TestRestTemplate http;
    @Autowired Environment environment;
    @Autowired JdbcTemplate jdbcTemplate;

    @BeforeEach
    void clearAuthRateLimitState() {
        jdbcTemplate.update("DELETE FROM auth_rate_limit_state");
    }

    @Test
    void unauthenticatedClientCanObtainCsrfCookieAndThenLogin() {
        ResponseEntity<JsonNode> csrf = http.exchange("/api/auth/csrf", HttpMethod.GET,
                HttpEntity.EMPTY, JsonNode.class);
        assertEquals(200, csrf.getStatusCode().value());
        String csrfCookie = csrf.getHeaders().getOrEmpty(HttpHeaders.SET_COOKIE).stream()
                .filter(value -> value.startsWith("XSRF-TOKEN="))
                .map(value -> value.substring("XSRF-TOKEN=".length(), value.indexOf(';')))
                .findFirst().orElseThrow();
        assertFalse(csrfCookie.isBlank());

        HttpHeaders loginHeaders = new HttpHeaders();
        loginHeaders.setContentType(org.springframework.http.MediaType.APPLICATION_JSON);
        loginHeaders.set(HttpHeaders.COOKIE, "XSRF-TOKEN=" + csrfCookie);
        loginHeaders.set("X-XSRF-TOKEN", csrfCookie);
        ResponseEntity<JsonNode> login = http.exchange("/api/auth/login", HttpMethod.POST,
                new HttpEntity<>(Map.of("email", EMAIL, "senha", PASSWORD), loginHeaders), JsonNode.class);

        assertEquals(200, login.getStatusCode().value(), String.valueOf(login.getBody()));
        assertFalse(login.getBody().has("token"));
        assertTrue(login.getHeaders().getOrEmpty(HttpHeaders.SET_COOKIE).stream()
                .anyMatch(value -> value.startsWith(AuthCookieTestSupport.AUTH_COOKIE + "=")));

        ResponseEntity<JsonNode> protectedProfile = http.exchange("/api/auth/me", HttpMethod.GET,
                HttpEntity.EMPTY, JsonNode.class);
        assertEquals(401, protectedProfile.getStatusCode().value(),
                "Only the CSRF bootstrap endpoint is public before login");
    }

    @Test
    void loginReturnsOnlyHttpOnlySameSiteCookieAndBearerTokenCannotAuthenticate() {
        assertEquals(DB, environment.getProperty("spring.datasource.url"),
                "Security tests must use the disposable H2 database.");

        ResponseEntity<JsonNode> login = AuthCookieTestSupport.login(http, EMAIL, PASSWORD);
        assertEquals(200, login.getStatusCode().value());
        assertNotNull(login.getBody().get("user"));
        assertFalse(login.getBody().has("token"), "JWT must not be exposed to JavaScript in JSON");
        assertNoCredentialProperties(login.getBody());

        String cookie = login.getHeaders().getOrEmpty(HttpHeaders.SET_COOKIE).stream()
                .filter(value -> value.startsWith(AuthCookieTestSupport.AUTH_COOKIE + "="))
                .findFirst().orElseThrow();
        assertTrue(cookie.contains("HttpOnly"));
        assertTrue(cookie.contains("SameSite=Lax"));
        assertTrue(cookie.contains("Path=/"));
        assertFalse(cookie.contains("Secure"), "Local HTTP test profile must permit local cookies");
        String jwt = AuthCookieTestSupport.authCookieValue(login.getHeaders());

        HttpHeaders cookieHeaders = new HttpHeaders();
        cookieHeaders.set(HttpHeaders.COOKIE, AuthCookieTestSupport.AUTH_COOKIE + "=" + jwt);
        ResponseEntity<JsonNode> currentUser = http.exchange("/api/auth/me", HttpMethod.GET,
                new HttpEntity<>(cookieHeaders), JsonNode.class);
        assertEquals(200, currentUser.getStatusCode().value());
        assertNoCredentialProperties(currentUser.getBody());

        HttpHeaders oldBearerHeaders = new HttpHeaders();
        oldBearerHeaders.setBearerAuth(jwt);
        ResponseEntity<JsonNode> oldBearer = http.exchange("/api/auth/me", HttpMethod.GET,
                new HttpEntity<>(oldBearerHeaders), JsonNode.class);
        assertEquals(401, oldBearer.getStatusCode().value(),
                "Legacy Authorization: Bearer must not bypass the cookie migration");
    }

    @Test
    void loginAndLogoutRequireCsrfAndLogoutExpiresTheCookie() {
        HttpHeaders noCsrf = new HttpHeaders();
        noCsrf.setContentType(org.springframework.http.MediaType.APPLICATION_JSON);
        ResponseEntity<JsonNode> blockedLogin = http.exchange("/api/auth/login", HttpMethod.POST,
                new HttpEntity<>(Map.of("email", EMAIL, "senha", PASSWORD), noCsrf), JsonNode.class);
        assertEquals(403, blockedLogin.getStatusCode().value());

        ResponseEntity<JsonNode> login = AuthCookieTestSupport.login(http, EMAIL, PASSWORD);
        assertEquals(200, login.getStatusCode().value());
        String jwt = AuthCookieTestSupport.authCookieValue(login.getHeaders());

        HttpHeaders missingCsrf = new HttpHeaders();
        missingCsrf.set(HttpHeaders.COOKIE, AuthCookieTestSupport.AUTH_COOKIE + "=" + jwt);
        ResponseEntity<JsonNode> blockedLogout = http.exchange("/api/auth/logout", HttpMethod.POST,
                new HttpEntity<>(Map.of(), missingCsrf), JsonNode.class);
        assertEquals(403, blockedLogout.getStatusCode().value());

        HttpHeaders validHeaders = AuthCookieTestSupport.authenticatedHeaders(http, jwt);
        ResponseEntity<JsonNode> logout = http.exchange("/api/auth/logout", HttpMethod.POST,
                new HttpEntity<>(Map.of(), validHeaders), JsonNode.class);
        assertEquals(200, logout.getStatusCode().value());
        assertTrue(logout.getHeaders().getOrEmpty(HttpHeaders.SET_COOKIE).stream()
                .anyMatch(value -> value.startsWith(AuthCookieTestSupport.AUTH_COOKIE + "=")
                        && value.contains("Max-Age=0")));

        ResponseEntity<JsonNode> afterLogout = http.exchange("/api/auth/me", HttpMethod.GET,
                HttpEntity.EMPTY, JsonNode.class);
        assertEquals(401, afterLogout.getStatusCode().value());
    }

    private void assertNoCredentialProperties(JsonNode node) {
        if (node == null) return;
        if (node.isObject()) {
            for (var property : node.properties()) {
                String name = property.getKey().toLowerCase(java.util.Locale.ROOT);
                assertFalse(java.util.Set.of("senha", "password", "hash", "senhahash", "passwordhash").contains(name),
                        "JSON must not expose a password or password-hash property: " + name);
            }
            node.values().forEach(this::assertNoCredentialProperties);
        } else if (node.isArray()) {
            node.values().forEach(this::assertNoCredentialProperties);
        }
    }
}
