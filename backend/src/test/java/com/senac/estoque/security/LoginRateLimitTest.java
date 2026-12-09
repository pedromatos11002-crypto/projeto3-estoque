package com.senac.estoque.security;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class LoginRateLimitTest {
    @Test
    void blocksAccountAfterFiveFailuresAndAutomaticallyUnlocks() {
        MutableClock clock = new MutableClock(Instant.parse("2026-12-09T12:00:00Z"));
        LoginRateLimit limiter = new LoginRateLimit(clock);

        for (int i = 0; i < 4; i++) assertFalse(limiter.registrarFalha("user@example.test", "192.0.2.1"));
        limiter.registrarSucesso("USER@example.test", "192.0.2.1");
        for (int i = 0; i < 4; i++) assertFalse(limiter.registrarFalha("user@example.test", "192.0.2.1"));
        assertTrue(limiter.registrarFalha("USER@example.test", "192.0.2.1"));
        ResponseStatusException blocked = assertThrows(ResponseStatusException.class,
                () -> limiter.verificar("user@example.test", "192.0.2.1"));
        assertEquals(HttpStatus.TOO_MANY_REQUESTS, blocked.getStatusCode());

        clock.advance(Duration.ofMinutes(5));
        assertDoesNotThrow(() -> limiter.verificar("user@example.test", "192.0.2.1"));
    }

    @Test
    void blocksIpAcrossAccountsAndSuccessfulLoginClearsFailureState() {
        LoginRateLimit limiter = new LoginRateLimit(new MutableClock(Instant.parse("2026-12-09T12:00:00Z")));
        for (int i = 0; i < 9; i++) assertFalse(limiter.registrarFalha("account-" + i, "192.0.2.9"));
        assertTrue(limiter.registrarFalha("account-9", "192.0.2.9"));
        assertThrows(ResponseStatusException.class, () -> limiter.verificar("different-account", "192.0.2.9"));

        limiter.registrarSucesso("valid-user", "192.0.2.9");
        assertDoesNotThrow(() -> limiter.verificar("different-account", "192.0.2.9"));
    }

    private static final class MutableClock extends Clock {
        private final AtomicReference<Instant> instant;
        private MutableClock(Instant initial) { instant = new AtomicReference<>(initial); }
        private void advance(Duration duration) { instant.updateAndGet(value -> value.plus(duration)); }
        @Override public ZoneId getZone() { return ZoneOffset.UTC; }
        @Override public Clock withZone(ZoneId zone) { return this; }
        @Override public Instant instant() { return instant.get(); }
    }
}
