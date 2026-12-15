package com.slsmart.identity.service;

import com.slsmart.identity.domain.LoginCredentials;
import com.slsmart.identity.domain.PlatformAdmin;
import com.slsmart.identity.domain.RefreshToken.RevocationReason;
import com.slsmart.identity.dto.PlatformAdminCreateRequest;
import com.slsmart.identity.dto.PlatformAdminResponse;
import com.slsmart.identity.repository.AppUserRepository;
import com.slsmart.identity.repository.PlatformAdminRepository;
import com.slsmart.shared.audit.AuditActions;
import com.slsmart.shared.audit.AuditEvent;
import com.slsmart.shared.exception.ApiException;
import com.slsmart.shared.exception.BusinessRuleException;
import com.slsmart.shared.exception.ErrorCode;
import com.slsmart.shared.exception.ErrorDetail;
import com.slsmart.shared.exception.ResourceNotFoundException;
import com.slsmart.shared.security.CurrentPrincipal;
import com.slsmart.shared.security.PrincipalType;
import com.slsmart.shared.tenant.TenantContext;
import com.slsmart.shared.validation.Normalizers;
import java.time.Clock;
import java.util.List;
import java.util.Objects;
import java.util.UUID;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.Sort;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

/** Ciclo de vida dos administradores da plataforma. A tabela só é visível em modo sistema. */
@Service
public class PlatformAdminService {

    private final PlatformAdminRepository admins;
    private final AppUserRepository users;
    private final PasswordEncoder passwordEncoder;
    private final PasswordPolicy passwordPolicy;
    private final RefreshTokenService refreshTokens;
    private final ApplicationEventPublisher events;
    private final Clock clock;
    private final TransactionTemplate tx;

    @SuppressWarnings("java:S107")
    public PlatformAdminService(PlatformAdminRepository admins, AppUserRepository users, PasswordEncoder passwordEncoder,
                                PasswordPolicy passwordPolicy, RefreshTokenService refreshTokens,
                                ApplicationEventPublisher events, Clock clock, TransactionTemplate tx) {
        this.admins = admins;
        this.users = users;
        this.passwordEncoder = passwordEncoder;
        this.passwordPolicy = passwordPolicy;
        this.refreshTokens = refreshTokens;
        this.events = events;
        this.clock = clock;
        this.tx = tx;
    }

    public List<PlatformAdminResponse> list() {
        return Objects.requireNonNull(TenantContext.callAsSystem(() -> tx.execute(status ->
                admins.findAll(Sort.by("fullName")).stream().map(this::toResponse).toList())));
    }

    public PlatformAdminResponse create(PlatformAdminCreateRequest request) {
        return Objects.requireNonNull(TenantContext.callAsSystem(() -> tx.execute(status -> createAdmin(request))));
    }

    public PlatformAdminResponse deactivate(UUID id) {
        return Objects.requireNonNull(TenantContext.callAsSystem(() -> tx.execute(status -> changeActive(id, false))));
    }

    public PlatformAdminResponse activate(UUID id) {
        return Objects.requireNonNull(TenantContext.callAsSystem(() -> tx.execute(status -> changeActive(id, true))));
    }

    private PlatformAdminResponse createAdmin(PlatformAdminCreateRequest request) {
        String email = Normalizers.email(request.email());
        String fullName = request.fullName().trim();
        passwordPolicy.validate(request.password(), email, "password");
        if (users.emailInUse(email, null)) {
            throw new ApiException(ErrorCode.DUPLICATE_VALUE, "Este e-mail já está em uso.",
                    List.of(new ErrorDetail("email", "E-mail já cadastrado.", "Unique")));
        }
        PlatformAdmin saved = admins.saveAndFlush(new PlatformAdmin(email, fullName,
                new LoginCredentials(passwordEncoder.encode(request.password()), true, clock.instant())));
        events.publishEvent(AuditEvent.of(AuditActions.PLATFORM_ADMIN_CREATED)
                .entity("PLATFORM_ADMIN", saved.getId()).build());
        return toResponse(saved);
    }

    private PlatformAdminResponse changeActive(UUID id, boolean active) {
        PlatformAdmin admin = admins.findById(id).orElseThrow(() -> new ResourceNotFoundException("Administrador"));
        if (admin.isActive() == active) {
            return toResponse(admin);
        }
        if (!active) {
            if (admin.getId().equals(CurrentPrincipal.require().subjectId())) {
                throw new BusinessRuleException("Você não pode desativar o seu próprio acesso.");
            }
            if (admins.countByActiveTrue() <= 1) {
                throw new BusinessRuleException("A plataforma precisa de ao menos um administrador ativo.");
            }
            admin.deactivate();
            refreshTokens.revokeAll(PrincipalType.PLATFORM_ADMIN, admin.getId(), RevocationReason.ACCESS_REVOKED);
            events.publishEvent(AuditEvent.of(AuditActions.PLATFORM_ADMIN_DEACTIVATED)
                    .entity("PLATFORM_ADMIN", admin.getId()).build());
        } else {
            admin.activate();
            events.publishEvent(AuditEvent.of(AuditActions.PLATFORM_ADMIN_ACTIVATED)
                    .entity("PLATFORM_ADMIN", admin.getId()).build());
        }
        return toResponse(admins.saveAndFlush(admin));
    }

    private PlatformAdminResponse toResponse(PlatformAdmin admin) {
        return new PlatformAdminResponse(admin.getId(), admin.getFullName(), admin.getEmail(), admin.isActive(),
                admin.getCredentials().isMustChangePassword(), admin.getCredentials().isLocked(clock.instant()),
                admin.getCredentials().getLastLoginAt(), admin.getCreatedAt());
    }
}
