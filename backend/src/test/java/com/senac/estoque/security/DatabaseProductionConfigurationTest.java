package com.senac.estoque.security;

import org.junit.jupiter.api.Test;

import java.io.InputStream;
import java.util.Properties;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class DatabaseProductionConfigurationTest {
    @Test
    void productionValidatesFlywaySchemaAndDoesNotLogSqlOrAutoBaseline() throws Exception {
        Properties production = load("application.properties");

        assertEquals("validate", production.getProperty("spring.jpa.hibernate.ddl-auto"));
        assertEquals("false", production.getProperty("spring.jpa.show-sql"));
        assertEquals("true", production.getProperty("spring.flyway.validate-on-migrate"));
        assertEquals("false", production.getProperty("spring.flyway.baseline-on-migrate"));
        assertEquals("OFF", production.getProperty("logging.level.org.hibernate.SQL"));
        assertEquals("OFF", production.getProperty("logging.level.org.hibernate.orm.jdbc.bind"));
        assertTrue(production.getProperty("spring.datasource.password").contains("${DB_PASSWORD}"));
        assertTrue(production.getProperty("spring.datasource.url").contains("${DB_URL}"));
    }

    @Test
    void localProfileKeepsPersistentH2AndExistingSchemaUpdateBehavior() throws Exception {
        Properties local = load("application-local.properties");

        assertTrue(local.getProperty("spring.datasource.url").startsWith("jdbc:h2:file:"));
        assertEquals("update", local.getProperty("spring.jpa.hibernate.ddl-auto"));
        assertEquals("false", local.getProperty("spring.jpa.show-sql"));
        assertEquals("true", local.getProperty("spring.flyway.baseline-on-migrate"));
        assertEquals("0", local.getProperty("spring.flyway.baseline-version"));
    }

    private Properties load(String name) throws Exception {
        try (InputStream input = getClass().getClassLoader().getResourceAsStream(name)) {
            if (input == null) throw new IllegalStateException("Missing test resource: " + name);
            Properties properties = new Properties();
            properties.load(input);
            return properties;
        }
    }
}
