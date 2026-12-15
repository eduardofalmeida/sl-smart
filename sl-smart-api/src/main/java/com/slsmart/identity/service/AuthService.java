package com.slsmart.identity.service;

import com.slsmart.identity.domain.AppUser;
import com.slsmart.identity.domain.LoginCredentials;
import com.slsmart.identity.domain.PlatformAdmin;
import com.slsmart.identity.domain.RefreshToken;
import com.slsmart.identity.domain.RefreshToken.RevocationReason;
import com.slsmart.identity.dto.ChangePasswordRequest;
import com.slsmart.identity.dto.LoginRequest;
import com.slsmart.identity.dto.MeResponse;
import com.slsmart.identity.repository.AppUserRepository;
import com.slsmart.identity.repository.PlatformAdminRepository;
import com.slsmart.identity.service.RefreshTokenService.RotationOutcome;
import com.slsmart.shared.audit.AuditActions;
import com.slsmart.shared.audit.AuditEvent;
import com.slsmart.shared.config.SlSmartProperties;
import com.slsmart.shared.exception.ApiException;
import com.slsmart.shared.exception.ErrorCode;
import com.slsmart.shared.exception.ErrorDetail;
import com.slsmart.shared.security.AuthenticatedPrincipal;
import com.slsmart.shared.security.PrincipalType;
import com.slsmart.shared.tenant.TenantContext;
import com.slsmart.shared.validation.Normalizers;
import com.slsmart.tenant.domain.TenantStatus;
import com.slsmart.tenant.dto.TenantSummary;
import com.slsmart.tenant.service.StoreService;
import com.slsmart.tenant.service.TenantService;
import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Fluxos de autenticação. Login e renovação precedem a identificação do tenant e, por isso, executam em
 * modo sistema; tentativas malsucedidas são confirmadas no banco (contador de bloqueio e auditoria) antes
 * de a falha ser devolvida ao cliente.
 */
@Service
public class AuthService {

    static final String INVALID_CREDENTIALS_MESSAGE =
            "E-mail ou senha inválidos. Após várias tentativas sem sucesso, o acesso é bloqueado temporariamente.";
    static final String SESSION_EXPIRED_MESSAGE = "Sua sessão expirou. Entre novamente.";

    private final AppUserRepository users;
    private final PlatformAdminRepository admins;
    private final RefreshTokenService refreshTokens;
    private final AccessTokenIssuer accessTokens;
    private final PrincipalFactory principals;
    private final TenantService tenantService;
    private final StoreService storeService;
    private final PasswordEncoder passwordEncoder;
    private final PasswordPolicy passwordPolicy;
    private final TransactionTemplate tx;
    private final ApplicationEventPublisher events;
    private final SlSmartProperties.Login loginProperties;
    private final Clock clock;
    private final String dummyHash;

    @SuppressWarnings("java:S107")
    public AuthService(AppUserRepository users, PlatformAdminRepository admins, RefreshTokenService refreshTokens,
                       AccessTokenIssuer accessTokens, PrincipalFactory principals, TenantService tenantService,
                       StoreService storeService, PasswordEncoder passwordEncoder, PasswordPolicy passwordPolicy,
                       TransactionTemplate tx, ApplicationEventPublisher events, SlSmartProperties properties,
                       Clock clock) {
        this.users = users;
        this.admins = admins;
        this.refreshTokens = refreshTokens;
        this.accessTokens = accessTokens;
        this.principals = principals;
        this.tenantService = tenantService;
        this.storeService = storeService;
        this.passwordEncoder = passwordEncoder;
        this.passwordPolicy = passwordPolicy;
        this.tx = tx;
        this.events = events;
        this.loginProperties = properties.security().login();
        this.clock = clock;
        this.dummyHash = passwordEncoder.encode(UUID.randomUUID().toString());
    }

    /** Resultado interno: a falha é lançada somente após o commit dos efeitos (contadores, auditoria). */
    private record Outcome<T>(T value, ApiException failure) {
        static <T> Outcome<T> ok(T value) {
            return new Outcome<>(value, null);
        }

        static <T> Outcome<T> fail(ErrorCode code, String message) {
            return new Outcome<>(null, new ApiException(code, message));
        }

        T orThrow() {
            if (failure != null) {
                throw failure;
            }
            return value;
        }
    }

    // ---- Login ----------------------------------------------------------------------------------

    public AuthSession login(LoginRequest request, ClientInfo client) {
        String email = Normalizers.email(request.email());
        Outcome<AuthSession> outcome = TenantContext.callAsSystem(() -> tx.execute(status ->
                attemptLogin(email, request.password(), client)));
        return outcome.orThrow();
    }

    private Outcome<AuthSession> attemptLogin(String email, String password, ClientInfo client) {
        Instant now = clock.instant();
        Optional<AppUser> user = users.findByEmail(email);
        if (user.isPresent()) {
            return loginUser(user.get(), password, client, now);
        }
        Optional<PlatformAdmin> admin = admins.findByEmail(email);
        if (admin.isPresent()) {
            return loginAdmin(admin.get(), password, client, now);
        }
        passwordEncoder.matches(password, dummyHash);
        audit(AuditActions.LOGIN_FAILED, null, "ANONYMOUS", null, email, "UNKNOWN_EMAIL");
        return invalidCredentials();
    }

    private Outcome<AuthSession> loginUser(AppUser user, String password, ClientInfo client, Instant now) {
        UUID tenantId = user.getTenantId();
        String failure = verifyPassword(user.getCredentials(), password, now);
        if (failure != null) {
            auditLoginFailure(tenantId, PrincipalType.USER, user.getId(), user.getEmail(), failure);
            return invalidCredentials();
        }
        if (!user.isActive()) {
            auditLoginFailure(tenantId, PrincipalType.USER, user.getId(), user.getEmail(), "USER_INACTIVE");
            return invalidCredentials();
        }
        boolean tenantActive = tenantService.findSummary(tenantId)
                .map(t -> t.status() == TenantStatus.ACTIVE).orElse(false);
        if (!tenantActive) {
            auditLoginFailure(tenantId, PrincipalType.USER, user.getId(), user.getEmail(), "TENANT_SUSPENDED");
            return Outcome.fail(ErrorCode.TENANT_SUSPENDED,
                    "O acesso da empresa está suspenso. Entre em contato com o suporte.");
        }
        user.getCredentials().registerSuccess(now);
        AuthenticatedPrincipal principal = principals.forUser(user);
        AuthSession session = new AuthSession(accessTokens.issue(principal),
                refreshTokens.startSession(PrincipalType.USER, user.getId(), tenantId, client),
                principal.passwordChangeRequired());
        audit(AuditActions.LOGIN_SUCCEEDED, tenantId, PrincipalType.USER.name(), user.getId(), user.getEmail(), null);
        return Outcome.ok(session);
    }

    private Outcome<AuthSession> loginAdmin(PlatformAdmin admin, String password, ClientInfo client, Instant now) {
        String failure = verifyPassword(admin.getCredentials(), password, now);
        if (failure == null && !admin.isActive()) {
            failure = "USER_INACTIVE";
        }
        if (failure != null) {
            auditLoginFailure(null, PrincipalType.PLATFORM_ADMIN, admin.getId(), admin.getEmail(), failure);
            return invalidCredentials();
        }
        admin.getCredentials().registerSuccess(now);
        AuthenticatedPrincipal principal = principals.forPlatformAdmin(admin);
        AuthSession session = new AuthSession(accessTokens.issue(principal),
                refreshTokens.startSession(PrincipalType.PLATFORM_ADMIN, admin.getId(), null, client),
                principal.passwordChangeRequired());
        audit(AuditActions.LOGIN_SUCCEEDED, null, PrincipalType.PLATFORM_ADMIN.name(), admin.getId(),
                admin.getEmail(), null);
        return Outcome.ok(session);
    }

    /** @return motivo da falha, ou {@code null} se a senha confere e a conta não está bloqueada */
    private String verifyPassword(LoginCredentials credentials, String password, Instant now) {
        if (credentials.isLocked(now)) {
            passwordEncoder.matches(password, dummyHash);
            return "ACCOUNT_LOCKED";
        }
        if (!passwordEncoder.matches(password, credentials.getPasswordHash())) {
            boolean locked = credentials.registerFailure(now, loginProperties.maxFailedAttempts(),
                    loginProperties.lockDuration());
            return locked ? "INVALID_PASSWORD_LOCKED" : "INVALID_PASSWORD";
        }
        return null;
    }

    private void auditLoginFailure(UUID tenantId, PrincipalType type, UUID id, String email, String reason) {
        audit(AuditActions.LOGIN_FAILED, tenantId, type.name(), id, email, reason);
        if ("INVALID_PASSWORD_LOCKED".equals(reason)) {
            audit(AuditActions.ACCOUNT_LOCKED, tenantId, type.name(), id, email, null);
        }
    }

    private static <T> Outcome<T> invalidCredentials() {
        return Outcome.fail(ErrorCode.INVALID_CREDENTIALS, INVALID_CREDENTIALS_MESSAGE);
    }

    // ---- Renovação e logout ---------------------------------------------------------------------

    public AuthSession refresh(String rawRefreshToken, ClientInfo client) {
        if (rawRefreshToken == null || rawRefreshToken.isBlank()) {
            throw new ApiException(ErrorCode.SESSION_EXPIRED, SESSION_EXPIRED_MESSAGE);
        }
        Outcome<AuthSession> outcome = TenantContext.callAsSystem(() -> tx.execute(status ->
                rotate(rawRefreshToken, client)));
        return outcome.orThrow();
    }

    private Outcome<AuthSession> rotate(String raw, ClientInfo client) {
        RotationOutcome outcome = refreshTokens.rotate(raw, client);
        return switch (outcome) {
            case RotationOutcome.Invalid invalid -> Outcome.fail(ErrorCode.SESSION_EXPIRED, SESSION_EXPIRED_MESSAGE);
            case RotationOutcome.Concurrent concurrent -> Outcome.fail(ErrorCode.REFRESH_TOKEN_ROTATED,
                    "A sessão foi renovada por outra requisição. Tente novamente.");
            case RotationOutcome.Reused reused -> {
                RefreshToken token = reused.token();
                audit(AuditActions.REFRESH_TOKEN_REUSE, token.getTenantId(), token.getSubjectType().name(),
                        token.getSubjectId(), null, "Sessão revogada por reutilização de token");
                yield Outcome.fail(ErrorCode.SESSION_EXPIRED, SESSION_EXPIRED_MESSAGE);
            }
            case RotationOutcome.Rotated rotated -> {
                Optional<AuthenticatedPrincipal> principal = currentPrincipalOf(rotated.previous());
                if (principal.isEmpty()) {
                    refreshTokens.revokeFamily(rotated.previous().getFamilyId(), RevocationReason.ACCESS_REVOKED);
                    yield Outcome.fail(ErrorCode.SESSION_EXPIRED, SESSION_EXPIRED_MESSAGE);
                }
                yield Outcome.ok(new AuthSession(accessTokens.issue(principal.get()), rotated.next(),
                        principal.get().passwordChangeRequired()));
            }
        };
    }

    /** Recalcula as autorizações; vazio se o titular foi desativado ou a empresa suspensa. */
    private Optional<AuthenticatedPrincipal> currentPrincipalOf(RefreshToken token) {
        if (token.getSubjectType() == PrincipalType.PLATFORM_ADMIN) {
            return admins.findById(token.getSubjectId()).filter(PlatformAdmin::isActive)
                    .map(principals::forPlatformAdmin);
        }
        return users.findByIdAndTenantId(token.getSubjectId(), token.getTenantId())
                .filter(AppUser::isActive)
                .filter(user -> tenantService.findSummary(user.getTenantId())
                        .map(t -> t.status() == TenantStatus.ACTIVE).orElse(false))
                .map(principals::forUser);
    }

    public void logout(String rawRefreshToken) {
        if (rawRefreshToken == null || rawRefreshToken.isBlank()) {
            return;
        }
        TenantContext.runAsSystem(() -> tx.executeWithoutResult(status ->
                refreshTokens.revokeSessionOf(rawRefreshToken, RevocationReason.LOGOUT)
                        .filter(token -> token.getRevokedAt() == null)
                        .ifPresent(token -> audit(AuditActions.LOGOUT, token.getTenantId(),
                                token.getSubjectType().name(), token.getSubjectId(), null, null))));
    }

    // ---- Perfil e senha -------------------------------------------------------------------------

    public MeResponse me(AuthenticatedPrincipal principal) {
        if (principal.isPlatformAdmin()) {
            return TenantContext.callAsSystem(() -> tx.execute(status -> {
                PlatformAdmin admin = admins.findById(principal.subjectId()).filter(PlatformAdmin::isActive)
                        .orElseThrow(AuthService::sessionExpired);
                AuthenticatedPrincipal current = principals.forPlatformAdmin(admin);
                return new MeResponse(admin.getId(), PrincipalType.PLATFORM_ADMIN, admin.getFullName(),
                        admin.getEmail(), null, sorted(current.roles()), List.of(), List.of(),
                        current.passwordChangeRequired());
            }));
        }
        return tx.execute(status -> {
            AppUser user = users.findByIdAndTenantId(principal.subjectId(), principal.tenantId())
                    .filter(AppUser::isActive).orElseThrow(AuthService::sessionExpired);
            AuthenticatedPrincipal current = principals.forUser(user);
            TenantSummary tenant = tenantService.findSummary(user.getTenantId())
                    .orElseThrow(AuthService::sessionExpired);
            return new MeResponse(user.getId(), PrincipalType.USER, user.getFullName(), user.getEmail(), tenant,
                    sorted(current.roles()), sorted(current.permissions()),
                    storeService.summaries(user.getTenantId(), current.storeIds()),
                    current.passwordChangeRequired());
        });
    }

    /**
     * Troca a senha do próprio usuário. Todas as sessões existentes são encerradas e uma nova sessão é
     * iniciada para o cliente atual.
     */
    public AuthSession changePassword(AuthenticatedPrincipal principal, ChangePasswordRequest request,
                                      ClientInfo client) {
        if (principal.isPlatformAdmin()) {
            return TenantContext.callAsSystem(() -> tx.execute(status -> {
                PlatformAdmin admin = admins.findById(principal.subjectId()).filter(PlatformAdmin::isActive)
                        .orElseThrow(AuthService::sessionExpired);
                applyNewPassword(admin.getCredentials(), admin.getEmail(), request);
                refreshTokens.revokeAll(PrincipalType.PLATFORM_ADMIN, admin.getId(), RevocationReason.PASSWORD_CHANGED);
                AuthenticatedPrincipal current = principals.forPlatformAdmin(admin);
                audit(AuditActions.PASSWORD_CHANGED, null, PrincipalType.PLATFORM_ADMIN.name(), admin.getId(),
                        null, null);
                return new AuthSession(accessTokens.issue(current),
                        refreshTokens.startSession(PrincipalType.PLATFORM_ADMIN, admin.getId(), null, client), false);
            }));
        }
        return tx.execute(status -> {
            AppUser user = users.findByIdAndTenantId(principal.subjectId(), principal.tenantId())
                    .filter(AppUser::isActive).orElseThrow(AuthService::sessionExpired);
            applyNewPassword(user.getCredentials(), user.getEmail(), request);
            AuthenticatedPrincipal current = principals.forUser(user);
            refreshTokens.revokeAll(PrincipalType.USER, user.getId(), RevocationReason.PASSWORD_CHANGED);
            audit(AuditActions.PASSWORD_CHANGED, user.getTenantId(), PrincipalType.USER.name(), user.getId(), null,
                    null);
            return new AuthSession(accessTokens.issue(current),
                    refreshTokens.startSession(PrincipalType.USER, user.getId(), user.getTenantId(), client), false);
        });
    }

    private void applyNewPassword(LoginCredentials credentials, String email, ChangePasswordRequest request) {
        if (!passwordEncoder.matches(request.currentPassword(), credentials.getPasswordHash())) {
            throw new ApiException(ErrorCode.BUSINESS_RULE_VIOLATION, "A senha atual está incorreta.",
                    List.of(new ErrorDetail("currentPassword", "Senha atual incorreta.", "Mismatch")));
        }
        passwordPolicy.validate(request.newPassword(), email, "newPassword");
        if (passwordEncoder.matches(request.newPassword(), credentials.getPasswordHash())) {
            throw new ApiException(ErrorCode.BUSINESS_RULE_VIOLATION, "A nova senha deve ser diferente da atual.",
                    List.of(new ErrorDetail("newPassword", "Escolha uma senha diferente da atual.", "Distinct")));
        }
        credentials.changePassword(passwordEncoder.encode(request.newPassword()), false, clock.instant());
    }

    // ---- Auxiliares -----------------------------------------------------------------------------

    private void audit(String action, UUID tenantId, String actorType, UUID actorId, String email, String reason) {
        events.publishEvent(AuditEvent.of(action)
                .tenant(tenantId)
                .actor(actorType, actorId, email)
                .entity(actorId == null ? null : actorType, actorId)
                .reason(reason)
                .build());
    }

    private static List<String> sorted(java.util.Set<String> values) {
        return values.stream().sorted().toList();
    }

    private static ApiException sessionExpired() {
        return new ApiException(ErrorCode.SESSION_EXPIRED, SESSION_EXPIRED_MESSAGE);
    }
}
