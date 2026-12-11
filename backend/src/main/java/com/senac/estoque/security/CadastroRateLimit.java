package com.senac.estoque.security;

import org.springframework.stereotype.Component;

/** Shared public administrator-registration limit backed by the application database. */
@Component
public final class CadastroRateLimit {
    private final AuthRateLimitStore store;

    public CadastroRateLimit(AuthRateLimitStore store) {
        this.store = store;
    }

    public void verificar(String address) {
        store.registrarTentativaCadastro(address);
    }
}
