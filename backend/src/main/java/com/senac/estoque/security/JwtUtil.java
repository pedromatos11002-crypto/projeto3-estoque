package com.senac.estoque.security;

import io.jsonwebtoken.*;
import io.jsonwebtoken.security.Keys;
import org.springframework.core.env.Environment;
import org.springframework.stereotype.Component;

import java.security.Key;
import java.nio.charset.StandardCharsets;
import java.util.Date;
import java.util.Locale;
import java.security.SecureRandom;
import org.springframework.core.env.Profiles;

@Component
public class JwtUtil {

    public static String normalizeRole(String role) {
        if (role == null || role.isBlank()) {
            return "";
        }

        String normalized = role.trim().toUpperCase(Locale.ROOT);
        normalized = normalized.replace("ROLE_", "");

        if ("ADMINISTRADOR".equals(normalized)) {
            return "ADMIN";
        }

        return normalized;
    }

    private final Key key;
    private final long expirationMs;

    public long getExpirationMs() {
        return expirationMs;
    }

    public JwtUtil(Environment env) {
        String secret = env.getProperty("JWT_SECRET");
        if (secret == null || secret.isBlank()) {
            if (!env.acceptsProfiles(Profiles.of("local"))) {
                throw new IllegalStateException("Configure JWT_SECRET com pelo menos 32 bytes.");
            }
            byte[] generatedSecret = new byte[32];
            new SecureRandom().nextBytes(generatedSecret);
            this.key = Keys.hmacShaKeyFor(generatedSecret);
        } else {
            this.key = Keys.hmacShaKeyFor(secret.getBytes(StandardCharsets.UTF_8));
        }

        String exp = env.getProperty("JWT_EXPIRATION_MS", "3600000");
        this.expirationMs = Long.parseLong(exp);
    }

    public String generateToken(String username, String role, Long userId, String name) {
        Date now = new Date();
        Date exp = new Date(now.getTime() + expirationMs);
        String normalizedRole = normalizeRole(role);

        return Jwts.builder()
                .setSubject(username)
                .claim("role", normalizedRole)
                .claim("userId", userId)
                .claim("name", name)
                .setIssuedAt(now)
                .setExpiration(exp)
                .signWith(key, SignatureAlgorithm.HS256)
                .compact();
    }

    public Jws<Claims> validateToken(String token) {
        return Jwts.parserBuilder().setSigningKey(key).build().parseClaimsJws(token);
    }
}
