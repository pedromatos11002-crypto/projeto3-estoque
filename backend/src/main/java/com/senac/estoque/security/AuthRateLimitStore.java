package com.senac.estoque.security;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import javax.sql.DataSource;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.server.ResponseStatusException;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Locale;
import java.util.function.Supplier;

@Component
@EnableScheduling
public class AuthRateLimitStore {

    private static final int MAX_ENTRIES = 100_000;

    private static final Duration LOGIN_WINDOW = Duration.ofMinutes(15);
    private static final Duration ACCOUNT_LOCK = Duration.ofMinutes(5);
    private static final Duration IP_LOCK = Duration.ofMinutes(15);
    private static final Duration SIGNUP_WINDOW = Duration.ofHours(1);

    private static final int ACCOUNT_FAILURE_LIMIT = 5;
    private static final int IP_FAILURE_LIMIT = 10;
    private static final int SIGNUP_REQUEST_LIMIT = 5;

    private static final String LOGIN_MESSAGE =
            "Muitas tentativas de acesso. Aguarde alguns minutos e tente novamente.";

    private static final String SIGNUP_MESSAGE =
            "Limite de cadastros atingido. Aguarde uma hora e tente novamente.";

    private final JdbcTemplate jdbc;
    private final TransactionTemplate transactions;
    private final RateLimitSubjectHasher subjectHasher;
    private final Clock clock;

    @Autowired
    public AuthRateLimitStore(
            JdbcTemplate jdbc,
            DataSource dataSource,
            RateLimitSubjectHasher subjectHasher) {

        this(
                jdbc,
                new DataSourceTransactionManager(dataSource),
                subjectHasher,
                Clock.systemUTC()
        );
    }

    AuthRateLimitStore(
            JdbcTemplate jdbc,
            org.springframework.transaction.PlatformTransactionManager transactionManager,
            RateLimitSubjectHasher subjectHasher,
            Clock clock) {

        this.jdbc = jdbc;
        this.transactions = new TransactionTemplate(transactionManager);
        this.subjectHasher = subjectHasher;
        this.clock = clock;
    }

    public static final class LoginReservation {
        private final String accountHash;
        private final String addressHash;
        private final Instant accountWindow;
        private final Instant addressWindow;
        private final boolean limitReached;
        private boolean completed;

        private LoginReservation(
                String accountHash, String addressHash,
                Instant accountWindow, Instant addressWindow,
                boolean limitReached) {
            this.accountHash = accountHash;
            this.addressHash = addressHash;
            this.accountWindow = accountWindow;
            this.addressWindow = addressWindow;
            this.limitReached = limitReached;
        }

        public boolean limitReached() {
            return limitReached;
        }
    }

    public LoginReservation reservarTentativaLogin(
            String account, String address) {

        String accountHash = hash(
                "LOGIN_ACCOUNT", normalizeAccount(account));

        String addressHash = hash(
                "LOGIN_IP", normalizeAddress(address));

        return inLockedTransaction(() -> {
            Instant now = clock.instant();

            if (isBlocked(read("LOGIN_ACCOUNT", accountHash), now)
                    || isBlocked(read("LOGIN_IP", addressHash), now)) {
                throw tooManyRequests(LOGIN_MESSAGE);
            }

            ensureCapacity(List.of(
                    new StateKey("LOGIN_ACCOUNT", accountHash),
                    new StateKey("LOGIN_IP", addressHash)
            ), LOGIN_MESSAGE);

            boolean accountBlocked = addFailure(
                    "LOGIN_ACCOUNT", accountHash,
                    ACCOUNT_FAILURE_LIMIT, ACCOUNT_LOCK,
                    LOGIN_WINDOW, now);

            boolean addressBlocked = addFailure(
                    "LOGIN_IP", addressHash,
                    IP_FAILURE_LIMIT, IP_LOCK,
                    LOGIN_WINDOW, now);

            return new LoginReservation(
                    accountHash,
                    addressHash,
                    read("LOGIN_ACCOUNT", accountHash).windowStartedAt,
                    read("LOGIN_IP", addressHash).windowStartedAt,
                    accountBlocked || addressBlocked);
        });
    }

    public void concluirSucessoLogin(LoginReservation reservation) {
        synchronized (reservation) {
            if (reservation.completed) {
                return;
            }

            inLockedTransaction(() -> {
                releaseReservation(
                        "LOGIN_ACCOUNT",
                        reservation.accountHash,
                        reservation.accountWindow,
                        ACCOUNT_FAILURE_LIMIT);

                releaseReservation(
                        "LOGIN_IP",
                        reservation.addressHash,
                        reservation.addressWindow,
                        IP_FAILURE_LIMIT);

                return null;
            });

            reservation.completed = true;
        }
    }

    private void releaseReservation(
            String scope, String subjectHash,
            Instant window, int threshold) {

        State state = read(scope, subjectHash);

        if (state == null
                || !state.windowStartedAt.equals(window)) {
            return;
        }

        int remaining = state.attempts - 1;

        if (remaining <= 0) {
            int deleted = jdbc.update(
                    "DELETE FROM auth_rate_limit_state "
                    + "WHERE scope = ? AND subject_hash = ?",
                    scope, subjectHash);

            decrementEntries(deleted);
            return;
        }

        Instant blockedUntil = remaining >= threshold
                ? state.blockedUntil : null;

        write(scope, subjectHash,
                state.windowStartedAt,
                remaining,
                blockedUntil,
                max(state.windowStartedAt.plus(LOGIN_WINDOW),
                        blockedUntil),
                true);
    }

    public void verificarLogin(String account, String address) {

        String accountHash = hash(
                "LOGIN_ACCOUNT", normalizeAccount(account));

        String addressHash = hash(
                "LOGIN_IP", normalizeAddress(address));

        inLockedTransaction(() -> {

            Instant now = clock.instant();

            ensureCapacity(
                    List.of(
                            new StateKey("LOGIN_ACCOUNT", accountHash),
                            new StateKey("LOGIN_IP", addressHash)
                    ),
                    LOGIN_MESSAGE
            );

            State accountState = read("LOGIN_ACCOUNT", accountHash);
            State addressState = read("LOGIN_IP", addressHash);

            if (isBlocked(accountState, now)
                    || isBlocked(addressState, now)) {

                throw tooManyRequests(LOGIN_MESSAGE);
            }

            return null;
        });
    }

    public boolean registrarFalhaLogin(String account, String address) {

        String accountHash = hash(
                "LOGIN_ACCOUNT", normalizeAccount(account));

        String addressHash = hash(
                "LOGIN_IP", normalizeAddress(address));

        return inLockedTransaction(() -> {

            Instant now = clock.instant();

            ensureCapacity(
                    List.of(
                            new StateKey("LOGIN_ACCOUNT", accountHash),
                            new StateKey("LOGIN_IP", addressHash)
                    ),
                    LOGIN_MESSAGE
            );

            boolean accountBlocked = addFailure(
                    "LOGIN_ACCOUNT",
                    accountHash,
                    ACCOUNT_FAILURE_LIMIT,
                    ACCOUNT_LOCK,
                    LOGIN_WINDOW,
                    now
            );

            boolean addressBlocked = addFailure(
                    "LOGIN_IP",
                    addressHash,
                    IP_FAILURE_LIMIT,
                    IP_LOCK,
                    LOGIN_WINDOW,
                    now
            );

            return accountBlocked || addressBlocked;
        });
    }

    public void registrarSucessoLogin(String account, String address) {

        String accountHash = hash(
                "LOGIN_ACCOUNT", normalizeAccount(account));

        inLockedTransaction(() -> {

            // Limpa somente as falhas da conta autenticada.
            // O contador compartilhado do IP permanece protegido.

            int deleted = jdbc.update(
                    "DELETE FROM auth_rate_limit_state "
                            + "WHERE scope = 'LOGIN_ACCOUNT' "
                            + "AND subject_hash = ?",
                    accountHash
            );

            decrementEntries(deleted);

            return null;
        });
    }

    public void registrarTentativaCadastro(String address) {

        String addressHash = hash(
                "SIGNUP_IP", normalizeAddress(address));

        inLockedTransaction(() -> {

            Instant now = clock.instant();

            ensureCapacity(
                    List.of(new StateKey("SIGNUP_IP", addressHash)),
                    SIGNUP_MESSAGE
            );

            State state = read("SIGNUP_IP", addressHash);

            if (state != null
                    && (isBlocked(state, now)
                    || state.attempts >= SIGNUP_REQUEST_LIMIT)) {

                throw tooManyRequests(SIGNUP_MESSAGE);
            }

            int attempts = state == null
                    ? 1
                    : state.attempts + 1;

            Instant start = state == null
                    ? now
                    : state.windowStartedAt;

            Instant expires = start.plus(SIGNUP_WINDOW);

            Instant blockedUntil = attempts >= SIGNUP_REQUEST_LIMIT
                    ? expires
                    : null;

            write(
                    "SIGNUP_IP",
                    addressHash,
                    start,
                    attempts,
                    blockedUntil,
                    expires,
                    state != null
            );

            return null;
        });
    }

    @Scheduled(
            fixedDelayString = "${app.auth-rate-limit.cleanup-interval:15m}"
    )
    public void limparExpirados() {

        inLockedTransaction(() -> null);
    }

    private boolean addFailure(
            String scope,
            String subjectHash,
            int threshold,
            Duration lock,
            Duration window,
            Instant now) {

        State previous = read(scope, subjectHash);

        // Não prolonga um bloqueio que já está ativo.
        if (isBlocked(previous, now)) {
            return true;
        }

        // Reinicia a contagem após o término do bloqueio.
        boolean reset = previous == null
                || previous.blockedUntil != null
                || !previous.windowStartedAt.plus(window).isAfter(now);

        int attempts = reset
                ? 1
                : previous.attempts + 1;

        Instant start = reset
                ? now
                : previous.windowStartedAt;

        Instant blockedUntil = attempts >= threshold
                ? now.plus(lock)
                : null;

        Instant expires = max(
                start.plus(window),
                blockedUntil
        );

        write(
                scope,
                subjectHash,
                start,
                attempts,
                blockedUntil,
                expires,
                previous != null
        );

        return blockedUntil != null
                && blockedUntil.isAfter(now);
    }

    private void ensureCapacity(
            List<StateKey> keys,
            String message) {

        long missing = keys.stream()
                .distinct()
                .filter(key -> !exists(key))
                .count();

        if (missing == 0) {
            return;
        }

        Integer activeEntries = jdbc.queryForObject(
                "SELECT active_entries "
                        + "FROM auth_rate_limit_mutex WHERE id = 1",
                Integer.class
        );

        if (activeEntries == null
                || activeEntries + missing > MAX_ENTRIES) {

            throw tooManyRequests(message);
        }
    }

    private boolean exists(StateKey key) {

        Integer found = jdbc.queryForObject(
                "SELECT COUNT(*) FROM auth_rate_limit_state "
                        + "WHERE scope = ? AND subject_hash = ?",
                Integer.class,
                key.scope,
                key.subjectHash
        );

        return found != null && found > 0;
    }

    private State read(String scope, String subjectHash) {

        List<State> rows = jdbc.query(
                "SELECT window_started_at, attempt_count, "
                        + "blocked_until, expires_at "
                        + "FROM auth_rate_limit_state "
                        + "WHERE scope = ? AND subject_hash = ? "
                        + "FOR UPDATE",
                (rs, rowNum) -> mapState(rs),
                scope,
                subjectHash
        );

        return rows.isEmpty()
                ? null
                : rows.getFirst();
    }

    private State mapState(ResultSet rs) throws SQLException {

        return new State(
                toInstant(rs.getObject(
                        "window_started_at", OffsetDateTime.class)),

                rs.getInt("attempt_count"),

                toInstant(rs.getObject(
                        "blocked_until", OffsetDateTime.class)),

                toInstant(rs.getObject(
                        "expires_at", OffsetDateTime.class))
        );
    }

    private void write(
            String scope,
            String subjectHash,
            Instant windowStart,
            int attempts,
            Instant blockedUntil,
            Instant expires,
            boolean update) {

        OffsetDateTime startValue = toUtc(windowStart);

        OffsetDateTime blockedValue = blockedUntil == null
                ? null
                : toUtc(blockedUntil);

        OffsetDateTime expiresValue = toUtc(expires);

        if (update) {

            jdbc.update(
                    "UPDATE auth_rate_limit_state "
                            + "SET window_started_at = ?, "
                            + "attempt_count = ?, "
                            + "blocked_until = ?, expires_at = ? "
                            + "WHERE scope = ? AND subject_hash = ?",

                    startValue,
                    attempts,
                    blockedValue,
                    expiresValue,
                    scope,
                    subjectHash
            );

        } else {

            jdbc.update(
                    "INSERT INTO auth_rate_limit_state "
                            + "(scope, subject_hash, window_started_at, "
                            + "attempt_count, blocked_until, expires_at) "
                            + "VALUES (?, ?, ?, ?, ?, ?)",

                    scope,
                    subjectHash,
                    startValue,
                    attempts,
                    blockedValue,
                    expiresValue
            );

            jdbc.update(
                    "UPDATE auth_rate_limit_mutex "
                            + "SET active_entries = active_entries + 1 "
                            + "WHERE id = 1"
            );
        }
    }

    private void deleteExpired(Instant now) {

        int deleted = jdbc.update(
                "DELETE FROM auth_rate_limit_state "
                        + "WHERE expires_at <= ?",
                toUtc(now)
        );

        decrementEntries(deleted);
    }

    private void decrementEntries(int count) {

        if (count > 0) {

            jdbc.update(
                    "UPDATE auth_rate_limit_mutex "
                            + "SET active_entries = active_entries - ? "
                            + "WHERE id = 1",
                    count
            );
        }
    }

    private <T> T inLockedTransaction(Supplier<T> action) {

        return transactions.execute(status -> {

            jdbc.queryForObject(
                    "SELECT id FROM auth_rate_limit_mutex "
                            + "WHERE id = 1 FOR UPDATE",
                    Integer.class
            );

            deleteExpired(clock.instant());

            return action.get();
        });
    }

    private String hash(String scope, String value) {

        return subjectHasher.hash(scope, value);
    }

    private static String normalizeAccount(String account) {

        return account == null
                ? ""
                : account.trim().toLowerCase(Locale.ROOT);
    }

    private static String normalizeAddress(String address) {

        return address == null || address.isBlank()
                ? "unknown"
                : address.trim();
    }

    private static boolean isBlocked(State state, Instant now) {

        return state != null
                && state.blockedUntil != null
                && state.blockedUntil.isAfter(now);
    }

    private static Instant max(Instant first, Instant second) {

        return second == null || first.isAfter(second)
                ? first
                : second;
    }

    private static OffsetDateTime toUtc(Instant value) {

        return value.atOffset(ZoneOffset.UTC);
    }

    private static Instant toInstant(OffsetDateTime value) {

        return value == null
                ? null
                : value.toInstant();
    }

    private static ResponseStatusException tooManyRequests(
            String message) {

        return new ResponseStatusException(
                HttpStatus.TOO_MANY_REQUESTS,
                message
        );
    }

    private record State(
            Instant windowStartedAt,
            int attempts,
            Instant blockedUntil,
            Instant expiresAt) {
    }

    private record StateKey(
            String scope,
            String subjectHash) {
    }
}