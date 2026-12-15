package com.slsmart.identity.dto;

import java.time.Instant;

/**
 * Access token entregue no corpo da resposta (o cliente o mantém somente em memória).
 * O refresh token segue em cookie httpOnly e nunca aparece no corpo.
 */
public record AuthTokenResponse(
        String accessToken,
        String tokenType,
        long expiresIn,
        Instant expiresAt,
        boolean passwordChangeRequired) {
}
