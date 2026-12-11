package com.senac.estoque.security;

import org.springframework.stereotype.Component;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

/** Shared temporary account and address login limits backed by the application database. */
@Component
public final class LoginRateLimit {
    private final AuthRateLimitStore store;

    public LoginRateLimit(AuthRateLimitStore store) {
        this.store = store;
    }

    public AuthRateLimitStore.LoginReservation reservar(
            String account, String address) {
        return store.reservarTentativaLogin(account, address);
    }

    public void concluirSucesso(
            AuthRateLimitStore.LoginReservation reservation) {
        store.concluirSucessoLogin(reservation);
    }

    public void verificar(String account, String address) {
        store.verificarLogin(account, address);
    }

    public boolean registrarFalha(String account, String address) {
        try {
            return store.registrarFalhaLogin(account, address);
        } catch (ResponseStatusException rateLimit) {
            if (rateLimit.getStatusCode().value() != HttpStatus.TOO_MANY_REQUESTS.value()) throw rateLimit;
            return true;
        }
    }

    public void registrarSucesso(String account, String address) {
        store.registrarSucessoLogin(account, address);
    }
}
