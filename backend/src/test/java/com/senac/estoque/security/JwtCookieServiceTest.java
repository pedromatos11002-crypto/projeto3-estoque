package com.senac.estoque.security;

import org.junit.jupiter.api.Test;
import org.springframework.mock.env.MockEnvironment;

import static org.junit.jupiter.api.Assertions.assertTrue;

class JwtCookieServiceTest {
    @Test
    void productionCookieUsesHostPrefixSecureHttpOnlyAndLax() {
        MockEnvironment environment = new MockEnvironment()
                .withProperty("JWT_SECRET", "test-only-secret-with-at-least-32-bytes")
                .withProperty("app.security.cookie-secure", "true");
        JwtCookieService cookies = new JwtCookieService(new JwtUtil(environment), environment);

        String header = cookies.create("test.jwt.value").toString();
        assertTrue(header.startsWith("__Host-ESTOQUE_AUTH="));
        assertTrue(header.contains("HttpOnly"));
        assertTrue(header.contains("Secure"));
        assertTrue(header.contains("SameSite=Lax"));
        assertTrue(header.contains("Path=/"));
        assertTrue(cookies.clear().toString().contains("Max-Age=0"));
    }
}
