package com.slsmart.shared.security;

import java.util.Optional;
import org.springframework.security.authentication.AuthenticationCredentialsNotFoundException;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;

/** Acesso ao principal autenticado da requisição atual. */
public final class CurrentPrincipal {

    private CurrentPrincipal() {
    }

    public static Optional<AuthenticatedPrincipal> get() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication instanceof JwtAuthenticationToken token && token.isAuthenticated()) {
            return Optional.of(AuthenticatedPrincipal.from(token.getToken()));
        }
        return Optional.empty();
    }

    public static AuthenticatedPrincipal require() {
        return get().orElseThrow(() -> new AuthenticationCredentialsNotFoundException("Requisição não autenticada."));
    }
}
