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
import java.util.Locale;
import java.util.Map;

/** Temporary per-account and per-IP failed-login limits, local to this application instance. */
@Component
public final class LoginRateLimit {
    private static final Logger log = LoggerFactory.getLogger(LoginRateLimit.class);
    private static final Duration WINDOW = Duration.ofMinutes(15);
    private static final int ACCOUNT_FAILURE_LIMIT = 5;
    private static final int IP_FAILURE_LIMIT = 10;
    private static final Duration ACCOUNT_LOCK = Duration.ofMinutes(5);
    private static final Duration IP_LOCK = Duration.ofMinutes(15);
    private static final int MAX_TRACKED_KEYS = 20_000;
    private static final String MESSAGE = "Muitas tentativas de acesso. Aguarde alguns minutos e tente novamente.";

    private final Clock clock;
    private final Map<String, FailureState> accountFailures = new HashMap<>();
    private final Map<String, FailureState> addressFailures = new HashMap<>();

    public LoginRateLimit() {
        this(Clock.systemUTC());
    }

    LoginRateLimit(Clock clock) {
        this.clock = clock;
    }

    public synchronized void verificar(String account, String address) {
        Instant now = clock.instant();
        String accountKey = accountKey(account);
        String addressKey = addressKey(address);
        purgeExpired(accountFailures, now);
        purgeExpired(addressFailures, now);
        if ((!accountFailures.containsKey(accountKey) && accountFailures.size() >= MAX_TRACKED_KEYS)
                || (!addressFailures.containsKey(addressKey) && addressFailures.size() >= MAX_TRACKED_KEYS)) {
            throw new ResponseStatusException(HttpStatus.TOO_MANY_REQUESTS, MESSAGE);
        }
        long accountWait = remaining(accountFailures.get(accountKey), now);
        long addressWait = remaining(addressFailures.get(addressKey), now);
        if (accountWait > 0 || addressWait > 0) {
            throw new ResponseStatusException(HttpStatus.TOO_MANY_REQUESTS, MESSAGE);
        }
    }

    /** Returns true when this failed attempt has reached either lock threshold. */
    public synchronized boolean registrarFalha(String account, String address) {
        Instant now = clock.instant();
        String accountKey = accountKey(account);
        String addressKey = addressKey(address);
        FailureState accountState = stateFor(accountFailures, accountKey, now);
        FailureState addressState = stateFor(addressFailures, addressKey, now);
        if (accountState == null || addressState == null) return true;
        boolean accountLocked = fail(accountState, ACCOUNT_FAILURE_LIMIT, ACCOUNT_LOCK, now);
        boolean addressLocked = fail(addressState, IP_FAILURE_LIMIT, IP_LOCK, now);
        if (accountLocked) log.warn("Login cooldown activated: scope=account accountRef={} remoteAddress={}", accountKey, safeAddress(address));
        if (addressLocked) log.warn("Login cooldown activated: scope=address accountRef={} remoteAddress={}", accountKey, safeAddress(address));
        return accountLocked || addressLocked;
    }

    public synchronized void registrarSucesso(String account, String address) {
        accountFailures.remove(accountKey(account));
        addressFailures.remove(addressKey(address));
    }

    private boolean fail(FailureState state, int limit, Duration lock, Instant now) {
        state.failures++;
        if (state.failures >= limit && state.blockedUntil == null) {
            state.blockedUntil = now.plus(lock);
        }
        return state.blockedUntil != null && state.blockedUntil.isAfter(now);
    }

    private FailureState stateFor(Map<String, FailureState> states, String key, Instant now) {
        purgeExpired(states, now);
        FailureState state = states.get(key);
        if (state == null) {
            if (states.size() >= MAX_TRACKED_KEYS) return null;
            state = new FailureState(now);
            states.put(key, state);
        }
        refresh(state, now);
        return state;
    }

    private long remaining(FailureState state, Instant now) {
        if (state == null) return 0;
        refresh(state, now);
        return state.blockedUntil == null ? 0 : Math.max(1, Duration.between(now, state.blockedUntil).toSeconds());
    }

    private void refresh(FailureState state, Instant now) {
        if (state.blockedUntil != null) {
            if (state.blockedUntil.isAfter(now)) return;
            state.windowStart = now;
            state.failures = 0;
            state.blockedUntil = null;
        } else if (!state.windowStart.plus(WINDOW).isAfter(now)) {
            state.windowStart = now;
            state.failures = 0;
        }
    }

    private void purgeExpired(Map<String, FailureState> states, Instant now) {
        Iterator<Map.Entry<String, FailureState>> iterator = states.entrySet().iterator();
        while (iterator.hasNext()) {
            FailureState state = iterator.next().getValue();
            if (!state.windowStart.plus(WINDOW).isAfter(now)
                    && (state.blockedUntil == null || !state.blockedUntil.isAfter(now))) iterator.remove();
        }
    }

    private static String accountKey(String account) {
        String normalized = account == null ? "" : account.trim().toLowerCase(Locale.ROOT);
        return digest("account:" + normalized);
    }

    private static String addressKey(String address) {
        return digest("address:" + safeAddress(address));
    }

    private static String safeAddress(String address) {
        return address == null || address.isBlank() ? "unknown" : address.trim();
    }

    private static String digest(String value) {
        try {
            byte[] hash = MessageDigest.getInstance("SHA-256").digest(value.getBytes(StandardCharsets.UTF_8));
            return java.util.HexFormat.of().formatHex(hash);
        } catch (NoSuchAlgorithmException impossible) {
            throw new IllegalStateException("SHA-256 is unavailable.", impossible);
        }
    }

    private static final class FailureState {
        private Instant windowStart;
        private int failures;
        private Instant blockedUntil;
        private FailureState(Instant now) { windowStart = now; }
    }
}
