package com.senac.estoque.integration;

import com.fasterxml.jackson.databind.JsonNode;
import org.springframework.boot.test.web.client.TestRestTemplate;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;

import java.util.Map;

final class AuthCookieTestSupport {
    static final String AUTH_COOKIE = "ESTOQUE_AUTH";
    private static final String CSRF_COOKIE = "XSRF-TOKEN";
    private static final String CSRF_HEADER = "X-XSRF-TOKEN";

    private AuthCookieTestSupport() {}

    static String csrfToken(TestRestTemplate http) {
        ResponseEntity<JsonNode> response = http.exchange(
                "/api/auth/csrf", HttpMethod.GET, HttpEntity.EMPTY, JsonNode.class);
        if (!response.getStatusCode().is2xxSuccessful()) {
            throw new AssertionError("CSRF token bootstrap failed: " + response.getStatusCode());
        }
        return cookieValue(response.getHeaders(), CSRF_COOKIE);
    }

    static HttpHeaders csrfHeaders(TestRestTemplate http) {
        String token = csrfToken(http);
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_JSON);
        headers.set(HttpHeaders.COOKIE, CSRF_COOKIE + "=" + token);
        headers.set(CSRF_HEADER, token);
        return headers;
    }

    static HttpHeaders authenticatedHeaders(TestRestTemplate http, String jwtCookie) {
        HttpHeaders headers = csrfHeaders(http);
        headers.set(HttpHeaders.COOKIE,
                AUTH_COOKIE + "=" + jwtCookie + "; " + CSRF_COOKIE + "=" + csrfValue(headers));
        return headers;
    }

    static void ensureCsrf(TestRestTemplate http, HttpHeaders headers) {
        if (headers.containsKey(CSRF_HEADER)) return;
        String token = csrfToken(http);
        String existingCookies = headers.getFirst(HttpHeaders.COOKIE);
        headers.set(HttpHeaders.COOKIE,
                (existingCookies == null || existingCookies.isBlank() ? "" : existingCookies + "; ")
                        + CSRF_COOKIE + "=" + token);
        headers.set(CSRF_HEADER, token);
    }

    static String authCookieValue(HttpHeaders headers) {
        return cookieValue(headers, AUTH_COOKIE);
    }

    static ResponseEntity<JsonNode> login(TestRestTemplate http, String email, String password) {
        HttpHeaders headers = csrfHeaders(http);
        return http.exchange("/api/auth/login", HttpMethod.POST,
                new HttpEntity<>(Map.of("email", email, "senha", password), headers), JsonNode.class);
    }

    private static String csrfValue(HttpHeaders headers) {
        String headerCookie = headers.getFirst(HttpHeaders.COOKIE);
        String marker = CSRF_COOKIE + "=";
        int start = headerCookie.indexOf(marker) + marker.length();
        int end = headerCookie.indexOf(';', start);
        return headerCookie.substring(start, end < 0 ? headerCookie.length() : end);
    }

    private static String cookieValue(HttpHeaders headers, String name) {
        String prefix = name + "=";
        return headers.getOrEmpty(HttpHeaders.SET_COOKIE).stream()
                .filter(value -> value.startsWith(prefix))
                .map(value -> value.substring(prefix.length(), value.indexOf(';') >= 0
                        ? value.indexOf(';') : value.length()))
                .filter(value -> !value.isBlank())
                .findFirst()
                .orElseThrow(() -> new AssertionError("Missing cookie " + name));
    }
}
