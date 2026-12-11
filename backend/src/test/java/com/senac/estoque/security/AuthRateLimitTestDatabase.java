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
        String name = "auth-rate-limit-" + UUID.randomUUID().toString().replace("-", "");
        this.dataSource = new DriverManagerDataSource(
                "jdbc:h2:mem:" + name + ";DB_CLOSE_DELAY=-1;LOCK_TIMEOUT=10000", "sa", "");
        this.dataSource.setDriverClassName("org.h2.Driver");
        Flyway.configure().dataSource(dataSource).load().migrate();
        this.jdbc = new JdbcTemplate(dataSource);
        this.subjectHasher = new RateLimitSubjectHasher(
                "rate-limit-test-secret-at-least-32-bytes-long".getBytes(java.nio.charset.StandardCharsets.UTF_8));
        this.store = new AuthRateLimitStore(jdbc, new DataSourceTransactionManager(dataSource), subjectHasher, clock);
    }

    AuthRateLimitStore anotherStoreInstance() {
        return new AuthRateLimitStore(jdbc, new DataSourceTransactionManager(dataSource), subjectHasher, clock);
    }
}
