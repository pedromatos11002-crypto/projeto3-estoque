package com.senac.estoque.security;

import org.flywaydb.core.Flyway;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.jdbc.datasource.DriverManagerDataSource;

import java.time.Clock;
import java.util.UUID;

final class AuthRateLimitTestDatabase {

    final DriverManagerDataSource dataSource;
    final JdbcTemplate jdbc;
    final RateLimitSubjectHasher subjectHasher;
    final Clock clock;
    final AuthRateLimitStore store;

    AuthRateLimitTestDatabase(Clock clock) {
        this.clock = clock;

        String name = UUID.randomUUID().toString().replace("-", "");

        boolean postgres = "true".equalsIgnoreCase(
                System.getenv("TEST_POSTGRES"));

        if (postgres) {
            String password = System.getenv("TEST_POSTGRES_PASSWORD");

            if (password == null || password.isBlank()) {
                throw new IllegalStateException(
                        "Senha do PostgreSQL de testes ausente.");
            }

            String schema = "auth_test_" + name;

            this.dataSource = new DriverManagerDataSource(
                    "jdbc:postgresql://127.0.0.1:5433/estoque_validacao?currentSchema=" + schema,
                    "estoque_teste",
                    password);

            this.dataSource.setDriverClassName("org.postgresql.Driver");

            Flyway.configure()
                    .dataSource(dataSource)
                    .schemas(schema)
                    .defaultSchema(schema)
                    .createSchemas(true)
                    .load()
                    .migrate();

        } else {
            this.dataSource = new DriverManagerDataSource(
                    "jdbc:h2:mem:auth-rate-limit-" + name
                            + ";DB_CLOSE_DELAY=-1;LOCK_TIMEOUT=10000",
                    "sa", "");

            this.dataSource.setDriverClassName("org.h2.Driver");

            Flyway.configure()
                    .dataSource(dataSource)
                    .load()
                    .migrate();
        }

        this.jdbc = new JdbcTemplate(dataSource);

        this.subjectHasher = new RateLimitSubjectHasher(
                "rate-limit-test-secret-at-least-32-bytes-long"
                        .getBytes(java.nio.charset.StandardCharsets.UTF_8));

        this.store = new AuthRateLimitStore(
                jdbc,
                new DataSourceTransactionManager(dataSource),
                subjectHasher,
                clock);
    }

    AuthRateLimitStore anotherStoreInstance() {
        return new AuthRateLimitStore(
                jdbc,
                new DataSourceTransactionManager(dataSource),
                subjectHasher,
                clock);
    }
}