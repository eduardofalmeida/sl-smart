package com.slsmart.identity.service;

import com.slsmart.identity.service.AccessTokenIssuer.IssuedAccessToken;
import com.slsmart.identity.service.RefreshTokenService.IssuedRefreshToken;

/** Sessão autenticada: access token (corpo da resposta) e refresh token (cookie httpOnly). */
public record AuthSession(IssuedAccessToken accessToken, IssuedRefreshToken refreshToken,
                          boolean passwordChangeRequired) {
}
