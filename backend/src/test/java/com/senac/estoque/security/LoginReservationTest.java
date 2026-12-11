package com.senac.estoque.security;

import org.junit.jupiter.api.Test;
import org.springframework.web.server.ResponseStatusException;

import java.time.Clock;
import java.util.ArrayList;
import java.util.concurrent.Callable;
import java.util.concurrent.Executors;
import java.util.concurrent.CountDownLatch;

import static org.junit.jupiter.api.Assertions.*;

class LoginReservationTest {

    @Test
    void tentativasSimultaneasRespeitamLimite() throws Exception {

        var db = new AuthRateLimitTestDatabase(Clock.systemUTC());
        var secondStore = db.anotherStoreInstance();
        var start = new CountDownLatch(1);

        try (var executor = Executors.newFixedThreadPool(12)) {

            var tasks = new ArrayList<Callable<Boolean>>();

            for (int i = 0; i < 12; i++) {

                var store = i % 2 == 0 ? db.store : secondStore;

                tasks.add(() -> {
                    start.await();

                    try {
                        store.reservarTentativaLogin(
                                "teste@example.com", "192.0.2.10");
                        return true;

                    } catch (ResponseStatusException ex) {
                        assertEquals(429, ex.getStatusCode().value());
                        return false;
                    }
                });
            }

            var futures = tasks.stream()
                    .map(executor::submit)
                    .toList();

            start.countDown();

            int accepted = 0;

            for (var future : futures) {
                if (future.get()) {
                    accepted++;
                }
            }

            assertEquals(5, accepted);
        }
    }

    @Test
    void loginsBemSucedidosNaoAcumulamFalhas() {

        var db = new AuthRateLimitTestDatabase(Clock.systemUTC());

        for (int i = 0; i < 20; i++) {

            var reservation = db.store.reservarTentativaLogin(
                    "teste@example.com", "192.0.2.10");

            assertFalse(reservation.limitReached());

            db.store.concluirSucessoLogin(reservation);
        }

        Integer count = db.jdbc.queryForObject(
                "SELECT COUNT(*) FROM auth_rate_limit_state",
                Integer.class);

        assertEquals(0, count.intValue());
    }

    @Test
    void sucessoNaoApagaFalhasAnteriores() {

        var db = new AuthRateLimitTestDatabase(Clock.systemUTC());

        for (int i = 0; i < 4; i++) {
            db.store.reservarTentativaLogin(
                    "teste@example.com", "192.0.2.10");
        }

        var reservation = db.store.reservarTentativaLogin(
                "teste@example.com", "192.0.2.10");

        db.store.concluirSucessoLogin(reservation);

        // Uma segunda conclusao nao deve reduzir o contador.
        db.store.concluirSucessoLogin(reservation);

        var next = db.store.reservarTentativaLogin(
                "teste@example.com", "192.0.2.10");

        assertTrue(next.limitReached());

        var error = assertThrows(
                ResponseStatusException.class,
                () -> db.store.reservarTentativaLogin(
                        "teste@example.com", "192.0.2.10"));

        assertEquals(429, error.getStatusCode().value());
    }
}