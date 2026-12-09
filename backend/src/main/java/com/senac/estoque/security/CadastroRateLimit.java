package com.senac.estoque.security;

import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;
import java.time.Instant;
import java.util.ArrayDeque;
import java.util.concurrent.ConcurrentHashMap;

/** Small in-process guard for public self-registration. */
public final class CadastroRateLimit {
    private static final long WINDOW_SECONDS = 3600;
    private static final int MAX_PER_WINDOW = 5;
    private static final ConcurrentHashMap<String, ArrayDeque<Long>> ATTEMPTS = new ConcurrentHashMap<>();
    private CadastroRateLimit() {}
    public static void verificar(String address) {
        long now = Instant.now().getEpochSecond();
        String key = address == null ? "unknown" : address;
        ArrayDeque<Long> recent = ATTEMPTS.computeIfAbsent(key, ignored -> new ArrayDeque<>());
        synchronized (recent) {
            while (!recent.isEmpty() && now - recent.peekFirst() >= WINDOW_SECONDS) recent.removeFirst();
            if (recent.size() >= MAX_PER_WINDOW) {
                throw new ResponseStatusException(HttpStatus.TOO_MANY_REQUESTS, "Muitas tentativas. Tente novamente mais tarde.");
            }
            recent.addLast(now);
        }
    }
}
