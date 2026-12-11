package com.senac.estoque.service;

import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertThrows;

class PdfProcessingGuardTest {
    @Test
    void limitsConcurrentProcessingAndReleasesPermitExactlyOnce() {
        PdfProcessingGuard guard = new PdfProcessingGuard(1, 5, Duration.ofMinutes(10), 10,
                Clock.systemUTC());

        PdfProcessingGuard.Lease lease = guard.acquire("admin@example.test");
        assertThrows(PdfProcessingLimitException.class, () -> guard.acquire("other@example.test"));
        lease.close();
        lease.close();
        assertDoesNotThrow(() -> guard.acquire("other@example.test").close());
    }

    @Test
    void limitsUploadsPerUserAndAllowsThemAgainAfterWindowExpires() {
        MutableClock clock = new MutableClock(Instant.parse("2026-12-11T12:00:00Z"));
        PdfProcessingGuard guard = new PdfProcessingGuard(1, 2, Duration.ofMinutes(10), 10, clock);

        guard.acquire("admin@example.test").close();
        guard.acquire("admin@example.test").close();
        assertThrows(PdfProcessingLimitException.class, () -> guard.acquire("admin@example.test"));

        clock.advance(Duration.ofMinutes(10));
        assertDoesNotThrow(() -> guard.acquire("admin@example.test").close());
    }

    @Test
    void capsTrackedUsersInsteadOfGrowingTheRateLimitMapWithoutBound() {
        PdfProcessingGuard guard = new PdfProcessingGuard(1, 5, Duration.ofMinutes(10), 1,
                Clock.systemUTC());

        guard.acquire("admin-a@example.test").close();
        assertThrows(PdfProcessingLimitException.class,
                () -> guard.acquire("admin-b@example.test"));
    }

    private static final class MutableClock extends Clock {
        private Instant instant;

        private MutableClock(Instant instant) {
            this.instant = instant;
        }

        private void advance(Duration duration) {
            instant = instant.plus(duration);
        }

        @Override
        public ZoneId getZone() {
            return ZoneId.of("UTC");
        }

        @Override
        public Clock withZone(ZoneId zone) {
            return this;
        }

        @Override
        public Instant instant() {
            return instant;
        }
    }
}
