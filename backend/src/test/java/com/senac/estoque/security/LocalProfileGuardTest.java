package com.senac.estoque.security;

import org.junit.jupiter.api.Test;
import org.springframework.context.support.GenericApplicationContext;
import org.springframework.core.env.MapPropertySource;
import org.springframework.core.io.support.SpringFactoriesLoader;
import org.springframework.context.ApplicationContextInitializer;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class LocalProfileGuardTest {

    private final LocalProfileGuard guard = new LocalProfileGuard();

    @Test
    void bloqueiaPerfilLocalNoRender() {
        try (var context = new GenericApplicationContext()) {
            context.getEnvironment().setActiveProfiles("local");
            context.getEnvironment().getPropertySources().addFirst(
                new MapPropertySource("test", Map.of("RENDER", "true"))
            );

            assertThrows(IllegalStateException.class,
                () -> guard.initialize(context));
        }
    }

    @Test
    void bloqueiaPerfilLocalEmProducao() {
        try (var context = new GenericApplicationContext()) {
            context.getEnvironment().setActiveProfiles("local", "prod");

            assertThrows(IllegalStateException.class,
                () -> guard.initialize(context));
        }
    }

    @Test
    void permiteDesenvolvimentoLocal() {
        try (var context = new GenericApplicationContext()) {
            context.getEnvironment().setActiveProfiles("local");
            context.getEnvironment().getPropertySources().addFirst(
                new MapPropertySource("test", Map.of(
                    "RENDER", "false",
                    "APP_ENV", "development"
                ))
            );

            assertDoesNotThrow(() -> guard.initialize(context));
        }
    }

    @Test
    void permiteProducaoSemPerfilLocal() {
        try (var context = new GenericApplicationContext()) {
            context.getEnvironment().setActiveProfiles("prod");

            assertDoesNotThrow(() -> guard.initialize(context));
        }
    }

    @Test
    void initializerEstaRegistrado() {
        assertTrue(SpringFactoriesLoader.loadFactoryNames(
            ApplicationContextInitializer.class,
            getClass().getClassLoader()
        ).contains(LocalProfileGuard.class.getName()));
    }
}