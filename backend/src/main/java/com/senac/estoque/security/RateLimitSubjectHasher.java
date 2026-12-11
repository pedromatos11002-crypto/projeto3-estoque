package com.senac.estoque.security;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;

/** Produces stable, domain-separated pseudonyms without persisting raw account names or addresses. */
@Component
public final class RateLimitSubjectHasher {
    private final SecretKeySpec key;

    @Autowired
    public RateLimitSubjectHasher(@Value("${app.auth-rate-limit.hmac-key}") String secret) {
        this(secret.getBytes(StandardCharsets.UTF_8));
    }

    RateLimitSubjectHasher(byte[] secret) {
        if (secret.length < 32) {
            throw new IllegalArgumentException("Rate-limit HMAC key must contain at least 32 bytes.");
        }
        this.key = new SecretKeySpec(secret.clone(), "HmacSHA256");
    }

    public String hash(String scope, String subject) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(key);
            mac.update(("estoque-auth-rate-limit-v1:" + scope + ":")
                    .getBytes(StandardCharsets.UTF_8));
            return java.util.HexFormat.of().formatHex(mac.doFinal(subject.getBytes(StandardCharsets.UTF_8)));
        } catch (GeneralSecurityException impossible) {
            throw new IllegalStateException("HMAC-SHA-256 is unavailable.", impossible);
        }
    }
}
