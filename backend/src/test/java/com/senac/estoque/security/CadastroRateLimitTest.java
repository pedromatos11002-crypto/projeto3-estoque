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
import static org.junit.jupiter.api.Assertions.assertThrows;

class CadastroRateLimitTest {
    @Test
    void sharesFiveRegistrationsPerIpAcrossInstancesAndExpiresTheWindow() {
        MutableClock clock = new MutableClock(Instant.parse("2026-12-09T12:00:00Z"));
        AuthRateLimitTestDatabase database = new AuthRateLimitTestDatabase(clock);
        CadastroRateLimit firstInstance = new CadastroRateLimit(database.store);
        CadastroRateLimit restartedInstance = new CadastroRateLimit(database.anotherStoreInstance());
        for (int i = 0; i < 5; i++) firstInstance.verificar("192.0.2.10");

        ResponseStatusException blocked = assertThrows(ResponseStatusException.class,
                () -> restartedInstance.verificar("192.0.2.10"));
        assertEquals(HttpStatus.TOO_MANY_REQUESTS, blocked.getStatusCode());
        assertDoesNotThrow(() -> firstInstance.verificar("192.0.2.11"));

        clock.advance(Duration.ofHours(1));
        database.store.limparExpirados();
        assertEquals(0, database.jdbc.queryForObject("SELECT COUNT(*) FROM auth_rate_limit_state", Integer.class));
        assertDoesNotThrow(() -> restartedInstance.verificar("192.0.2.10"));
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
