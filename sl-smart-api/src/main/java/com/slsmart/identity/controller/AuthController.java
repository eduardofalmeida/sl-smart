package com.slsmart.identity.controller;

import com.slsmart.identity.dto.AuthTokenResponse;
import com.slsmart.identity.dto.ChangePasswordRequest;
import com.slsmart.identity.dto.LoginRequest;
import com.slsmart.identity.dto.MeResponse;
import com.slsmart.identity.service.AuthService;
import com.slsmart.identity.service.AuthSession;
import com.slsmart.identity.service.ClientInfo;
import com.slsmart.shared.config.SlSmartProperties;
import com.slsmart.shared.security.CurrentPrincipal;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirements;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import java.time.Clock;
import java.time.Duration;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseCookie;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.CookieValue;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/auth")
@Tag(name = "Autenticação", description = "Login, renovação de sessão, logout e troca de senha. "
        + "O refresh token trafega exclusivamente em cookie httpOnly (SameSite=Strict).")
public class AuthController {

    private final AuthService authService;
    private final SlSmartProperties.RefreshToken cookieProperties;
    private final Clock clock;

    public AuthController(AuthService authService, SlSmartProperties properties, Clock clock) {
        this.authService = authService;
        this.cookieProperties = properties.security().refreshToken();
        this.clock = clock;
    }

    @PostMapping("/login")
    @SecurityRequirements
    @Operation(summary = "Entrar", description = "Credenciais inválidas, conta inativa ou bloqueada respondem "
            + "401 INVALID_CREDENTIALS (sem revelar o motivo). Após 5 falhas o acesso é bloqueado por 15 minutos.")
    public ResponseEntity<AuthTokenResponse> login(@Valid @RequestBody LoginRequest request,
                                                   HttpServletRequest http) {
        return withSession(authService.login(request, clientInfo(http)));
    }

    @PostMapping("/refresh")
    @SecurityRequirements
    @Operation(summary = "Renovar a sessão", description = "Usa o cookie de refresh token e o rotaciona. "
            + "409 REFRESH_TOKEN_ROTATED indica renovação concorrente (repita a chamada); "
            + "401 SESSION_EXPIRED exige novo login.")
    public ResponseEntity<AuthTokenResponse> refresh(HttpServletRequest http) {
        return withSession(authService.refresh(refreshCookie(http), clientInfo(http)));
    }

    @PostMapping("/logout")
    @SecurityRequirements
    @Operation(summary = "Sair", description = "Revoga a sessão do cookie atual e remove o cookie.")
    public ResponseEntity<Void> logout(HttpServletRequest http) {
        authService.logout(refreshCookie(http));
        return ResponseEntity.noContent().header(HttpHeaders.SET_COOKIE, clearCookie().toString()).build();
    }

    @GetMapping("/me")
    @Operation(summary = "Perfil e autorizações atuais")
    public MeResponse me() {
        return authService.me(CurrentPrincipal.require());
    }

    @PostMapping("/change-password")
    @Operation(summary = "Trocar a própria senha", description = "Encerra todas as sessões e inicia uma nova.")
    public ResponseEntity<AuthTokenResponse> changePassword(@Valid @RequestBody ChangePasswordRequest request,
                                                            HttpServletRequest http) {
        return withSession(authService.changePassword(CurrentPrincipal.require(), request, clientInfo(http)));
    }

    private ResponseEntity<AuthTokenResponse> withSession(AuthSession session) {
        Duration maxAge = Duration.between(clock.instant(), session.refreshToken().expiresAt());
        ResponseCookie cookie = baseCookie(session.refreshToken().value()).maxAge(maxAge).build();
        AuthTokenResponse body = new AuthTokenResponse(session.accessToken().value(), "Bearer",
                session.accessToken().expiresInSeconds(), session.accessToken().expiresAt(),
                session.passwordChangeRequired());
        return ResponseEntity.ok()
                .header(HttpHeaders.SET_COOKIE, cookie.toString())
                .header(HttpHeaders.CACHE_CONTROL, "no-store")
                .body(body);
    }

    private ResponseCookie clearCookie() {
        return baseCookie("").maxAge(Duration.ZERO).build();
    }

    private ResponseCookie.ResponseCookieBuilder baseCookie(String value) {
        return ResponseCookie.from(cookieProperties.cookieName(), value)
                .httpOnly(true)
                .secure(cookieProperties.cookieSecure())
                .sameSite("Strict")
                .path(cookieProperties.cookiePath());
    }

    private String refreshCookie(HttpServletRequest http) {
        if (http.getCookies() == null) {
            return null;
        }
        for (var cookie : http.getCookies()) {
            if (cookieProperties.cookieName().equals(cookie.getName())) {
                return cookie.getValue();
            }
        }
        return null;
    }

    private static ClientInfo clientInfo(HttpServletRequest http) {
        return new ClientInfo(http.getHeader(HttpHeaders.USER_AGENT), http.getRemoteAddr());
    }
}
