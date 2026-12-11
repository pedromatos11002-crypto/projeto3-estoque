package com.senac.estoque.security;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.*;

class LoginRateLimitTest {

    @Test
    void sharesAccountLockAcrossInstancesAndAutomaticallyUnlocks() {

        MutableClock clock = new MutableClock(
                Instant.parse("2026-12-09T12:00:00Z"));

        AuthRateLimitTestDatabase database =
                new AuthRateLimitTestDatabase(clock);

        LoginRateLimit firstInstance =
                new LoginRateLimit(database.store);

        LoginRateLimit restartedInstance =
                new LoginRateLimit(database.anotherStoreInstance());

        for (int i = 0; i < 4; i++) {
            assertFalse(firstInstance.registrarFalha(
                    "user@example.test", "192.0.2.1"));
        }

        firstInstance.registrarSucesso(
                "USER@example.test", "192.0.2.1");

        for (int i = 0; i < 4; i++) {
            assertFalse(firstInstance.registrarFalha(
                    "user@example.test", "192.0.2.1"));
        }

        assertTrue(restartedInstance.registrarFalha(
                "USER@example.test", "192.0.2.1"));

        ResponseStatusException blocked = assertThrows(
                ResponseStatusException.class,
                () -> firstInstance.verificar(
                        "user@example.test", "192.0.2.1"));

        assertEquals(
                HttpStatus.TOO_MANY_REQUESTS,
                blocked.getStatusCode());

        clock.advance(Duration.ofMinutes(5));

        assertDoesNotThrow(() ->
                restartedInstance.verificar(
                        "user@example.test", "192.0.2.1"));
    }

    @Test
    void blocksIpAcrossAccountsAndSuccessDoesNotClearSharedIpState() {

        MutableClock clock = new MutableClock(
                Instant.parse("2026-12-09T12:00:00Z"));

        AuthRateLimitTestDatabase database =
                new AuthRateLimitTestDatabase(clock);

        LoginRateLimit firstInstance =
                new LoginRateLimit(database.store);

        LoginRateLimit secondInstance =
                new LoginRateLimit(database.anotherStoreInstance());

        for (int i = 0; i < 9; i++) {
            assertFalse(firstInstance.registrarFalha(
                    "account-" + i, "192.0.2.9"));
        }

        secondInstance.registrarSucesso(
                "valid-user", "192.0.2.9");

        assertTrue(secondInstance.registrarFalha(
                "account-9", "192.0.2.9"));

        assertThrows(
                ResponseStatusException.class,
                () -> firstInstance.verificar(
                        "different-account", "192.0.2.9"));

        secondInstance.registrarSucesso(
                "valid-user", "192.0.2.9");

        assertThrows(
                ResponseStatusException.class,
                () -> firstInstance.verificar(
                        "different-account", "192.0.2.9"));

        clock.advance(Duration.ofMinutes(15));

        assertDoesNotThrow(() ->
                firstInstance.verificar(
                        "different-account", "192.0.2.9"));
    }

    @Test
    void serializesConcurrentFailuresAcrossInstances() throws Exception {

        AuthRateLimitTestDatabase database =
                new AuthRateLimitTestDatabase(Clock.systemUTC());

        int parallelAttempts = 12;

        try (var executor =
                     Executors.newFixedThreadPool(parallelAttempts)) {

            List<Callable<Boolean>> attempts = new ArrayList<>();

            for (int i = 0; i < parallelAttempts; i++) {

                LoginRateLimit limiter =
                        new LoginRateLimit(
                                database.anotherStoreInstance());

                attempts.add(() -> limiter.registrarFalha(
                        "race@example.test", "192.0.2.55"));
            }

            var results = executor.invokeAll(attempts);

            assertEquals(parallelAttempts, results.size());

            for (var result : results) {
                result.get();
            }
        }

        Integer storedAccountAttempts =
                database.jdbc.queryForObject(
                        "SELECT attempt_count "
                                + "FROM auth_rate_limit_state "
                                + "WHERE scope = 'LOGIN_ACCOUNT'",
                        Integer.class);

        Integer storedIpAttempts =
                database.jdbc.queryForObject(
                        "SELECT attempt_count "
                                + "FROM auth_rate_limit_state "
                                + "WHERE scope = 'LOGIN_IP'",
                        Integer.class);

        assertEquals(5, storedAccountAttempts);
        assertEquals(10, storedIpAttempts);

        LoginRateLimit limiter =
                new LoginRateLimit(database.anotherStoreInstance());

        assertThrows(
                ResponseStatusException.class,
                () -> limiter.verificar(
                        "race@example.test", "192.0.2.55"));
    }

    @Test
    void storesOnlyKeyedPseudonymsInsteadOfEmailsOrAddresses() {

        AuthRateLimitTestDatabase database =
                new AuthRateLimitTestDatabase(Clock.systemUTC());

        LoginRateLimit limiter =
                new LoginRateLimit(database.store);

        limiter.registrarFalha(
                "private-person@example.test",
                "198.51.100.42");

        List<String> storedSubjects = database.jdbc.query(
                "SELECT subject_hash FROM auth_rate_limit_state",
                (rows, rowNum) -> rows.getString(1).trim());

        assertEquals(2, storedSubjects.size());

        for (String value : storedSubjects) {

            assertEquals(64, value.length());
            assertFalse(value.contains("private-person"));
            assertFalse(value.contains("198.51.100.42"));
        }
    }

    @Test
    void blockedAttemptsDoNotExtendAccountLock() {

        MutableClock clock = new MutableClock(
                Instant.parse("2026-12-09T12:00:00Z"));

        AuthRateLimitTestDatabase database =
                new AuthRateLimitTestDatabase(clock);

        LoginRateLimit limiter =
                new LoginRateLimit(database.store);

        for (int i = 0; i < 5; i++) {
            limiter.registrarFalha(
                    "blocked@example.test", "192.0.2.20");
        }

        clock.advance(Duration.ofMinutes(4));

        assertTrue(limiter.registrarFalha(
                "blocked@example.test", "192.0.2.20"));

        clock.advance(Duration.ofMinutes(1));

        assertDoesNotThrow(() ->
                limiter.verificar(
                        "blocked@example.test", "192.0.2.20"));

        assertFalse(limiter.registrarFalha(
                "blocked@example.test", "192.0.2.20"));
    }

    private static final class MutableClock extends Clock {

        private final AtomicReference<Instant> instant;

        private MutableClock(Instant initial) {
            instant = new AtomicReference<>(initial);
        }

        private void advance(Duration duration) {
            instant.updateAndGet(value -> value.plus(duration));
        }

        @Override
        public ZoneId getZone() {
            return ZoneOffset.UTC;
        }

        @Override
        public Clock withZone(ZoneId zone) {
            return this;
        }

        @Override
        public Instant instant() {
            return instant.get();
        }
    }
}