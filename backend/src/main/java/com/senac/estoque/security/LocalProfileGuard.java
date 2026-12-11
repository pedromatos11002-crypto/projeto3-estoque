package com.senac.estoque.security;

import org.springframework.context.ApplicationContextInitializer;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.core.env.Profiles;

public class LocalProfileGuard implements
        ApplicationContextInitializer<ConfigurableApplicationContext> {

    @Override
    public void initialize(ConfigurableApplicationContext context) {

        var environment = context.getEnvironment();

        boolean local = environment.acceptsProfiles(
                Profiles.of("local"));

        boolean render = "true".equalsIgnoreCase(
                environment.getProperty("RENDER"));

        boolean production = "production".equalsIgnoreCase(
                environment.getProperty("APP_ENV"))
                || environment.acceptsProfiles(
                        Profiles.of("prod", "production"));

        if (local && (render || production)) {
            throw new IllegalStateException(
                    "O perfil local nao pode ser utilizado em producao.");
        }
    }
}