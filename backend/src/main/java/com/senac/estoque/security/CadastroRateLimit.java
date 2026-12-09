package com.senac.estoque.security;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ResponseStatusException;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;

/** In-process rate limit for public administrator registration. */
@Component
public final class CadastroRateLimit {
    private static final Logger log = LoggerFactory.getLogger(CadastroRateLimit.class);
    private static final Duration WINDOW = Duration.ofHours(1);
    private static final int MAX_REQUESTS = 5;
    private static final int MAX_TRACKED_ADDRESSES = 10_000;
    private static final String MESSAGE = "Limite de cadastros atingido. Aguarde uma hora e tente novamente.";

    private final Clock clock;
    private final Map<String, WindowState> attempts = new HashMap<>();

    public CadastroRateLimit() {
        this(Clock.systemUTC());
    }

    CadastroRateLimit(Clock clock) {
        this.clock = clock;
    }

    public synchronized void verificar(String address) {
        Instant now = clock.instant();
        purgeExpired(now);
        String safeAddress = address == null || address.isBlank() ? "unknown" : address.trim();
        String addressKey = digest(safeAddress);
        WindowState state = attempts.get(addressKey);
        if (state == null || !state.windowStart.plus(WINDOW).isAfter(now)) {
            if (state == null && attempts.size() >= MAX_TRACKED_ADDRESSES) {
                throw new ResponseStatusException(HttpStatus.TOO_MANY_REQUESTS, MESSAGE);
            }
            state = new WindowState(now);
            attempts.put(addressKey, state);
        }
        if (state.count >= MAX_REQUESTS) {
            log.warn("Administrator registration rate limit reached for remote address {}", safeAddress);
            throw new ResponseStatusException(HttpStatus.TOO_MANY_REQUESTS, MESSAGE);
        }
        state.count++;
    }

    private void purgeExpired(Instant now) {
        Iterator<Map.Entry<String, WindowState>> iterator = attempts.entrySet().iterator();
        while (iterator.hasNext()) {
            if (!iterator.next().getValue().windowStart.plus(WINDOW).isAfter(now)) iterator.remove();
        }
    }

    private static String digest(String value) {
        try {
            byte[] hash = MessageDigest.getInstance("SHA-256").digest(value.getBytes(StandardCharsets.UTF_8));
            return java.util.HexFormat.of().formatHex(hash);
        } catch (NoSuchAlgorithmException impossible) {
            throw new IllegalStateException("SHA-256 is unavailable.", impossible);
        }
    }

    private static final class WindowState {
        private final Instant windowStart;
        private int count;
        private WindowState(Instant now) { windowStart = now; }
    }
}
