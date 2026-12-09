package com.senac.estoque.security;

import jakarta.servlet.http.Cookie;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.core.env.Environment;
import org.springframework.core.env.Profiles;
import org.springframework.http.ResponseCookie;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.util.Arrays;

@Component
public class JwtCookieService {
    private static final String LOCAL_COOKIE_NAME = "ESTOQUE_AUTH";
    private static final String SECURE_COOKIE_NAME = "__Host-ESTOQUE_AUTH";

    private final JwtUtil jwtUtil;
    private final boolean secure;
    private final String cookieName;

    public JwtCookieService(JwtUtil jwtUtil, Environment environment) {
        this.jwtUtil = jwtUtil;
        this.secure = environment.getProperty("app.security.cookie-secure", Boolean.class,
                !environment.acceptsProfiles(Profiles.of("local")));
        this.cookieName = secure ? SECURE_COOKIE_NAME : LOCAL_COOKIE_NAME;
    }

    public String getToken(HttpServletRequest request) {
        Cookie[] cookies = request.getCookies();
        if (cookies == null) return null;
        return Arrays.stream(cookies)
                .filter(cookie -> cookieName.equals(cookie.getName()))
                .map(Cookie::getValue)
                .findFirst()
                .orElse(null);
    }

    public ResponseCookie create(String token) {
        return ResponseCookie.from(cookieName, token)
                .httpOnly(true)
                .secure(secure)
                .sameSite("Lax")
                .path("/")
                .maxAge(Duration.ofMillis(jwtUtil.getExpirationMs()))
                .build();
    }

    public ResponseCookie clear() {
        return ResponseCookie.from(cookieName, "")
                .httpOnly(true)
                .secure(secure)
                .sameSite("Lax")
                .path("/")
                .maxAge(Duration.ZERO)
                .build();
    }

    public String getCookieName() {
        return cookieName;
    }
}
