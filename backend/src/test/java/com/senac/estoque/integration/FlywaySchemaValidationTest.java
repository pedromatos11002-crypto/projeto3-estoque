package com.senac.estoque.integration;

import org.junit.jupiter.api.Test;
import org.flywaydb.core.Flyway;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

import static org.junit.jupiter.api.Assertions.assertEquals;

@SpringBootTest
class FlywaySchemaValidationTest {
    private static final String DB = "jdbc:h2:mem:flyway-schema-validation;DB_CLOSE_DELAY=-1;DB_CLOSE_ON_EXIT=FALSE";

    @Autowired
    private Flyway flyway;

    @DynamicPropertySource
    static void configureDisposableDatabase(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", () -> DB);
        registry.add("spring.datasource.username", () -> "sa");
        registry.add("spring.datasource.password", () -> "");
        registry.add("spring.datasource.driver-class-name", () -> "org.h2.Driver");
        registry.add("spring.jpa.properties.hibernate.dialect", () -> "org.hibernate.dialect.H2Dialect");
        registry.add("spring.jpa.hibernate.ddl-auto", () -> "validate");
        registry.add("spring.flyway.baseline-on-migrate", () -> "false");
        registry.add("ADMIN_EMAIL", () -> "flyway-test@example.test");
        registry.add("ADMIN_PASSWORD", () -> "Flyway-test-password-123!");
        registry.add("JWT_SECRET", () -> "test-only-jwt-secret-with-at-least-32-bytes");
    }

    @Test
    void versionedSchemaSupportsHibernateValidation() {
        assertEquals("4", flyway.info().current().getVersion().getVersion());
    }
}
