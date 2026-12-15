package com.slsmart.identity.service;

import com.slsmart.identity.domain.AppUser;
import com.slsmart.identity.domain.LoginCredentials;
import com.slsmart.identity.domain.PermissionEffect;
import com.slsmart.identity.domain.RefreshToken.RevocationReason;
import com.slsmart.identity.dto.OwnerRequest;
import com.slsmart.identity.dto.UserCreateRequest;
import com.slsmart.identity.dto.UserFilter;
import com.slsmart.identity.dto.UserResponse;
import com.slsmart.identity.dto.UserUpdateRequest;
import com.slsmart.identity.mapper.UserMapper;
import com.slsmart.billing.service.UsageLimitService;
import com.slsmart.identity.repository.AppUserRepository;
import com.slsmart.shared.audit.AuditActions;
import com.slsmart.shared.audit.AuditEvent;
import com.slsmart.shared.domain.Versions;
import com.slsmart.shared.exception.ApiException;
import com.slsmart.shared.exception.BusinessRuleException;
import com.slsmart.shared.exception.ErrorCode;
import com.slsmart.shared.exception.ErrorDetail;
import com.slsmart.shared.security.AuthenticatedPrincipal;
import com.slsmart.shared.security.CurrentPrincipal;
import com.slsmart.shared.security.PrincipalType;
import com.slsmart.shared.tenant.CrossTenantGuard;
import com.slsmart.shared.tenant.TenantContext;
import com.slsmart.shared.validation.Normalizers;
import com.slsmart.shared.web.PageResponse;
import com.slsmart.shared.web.Pageables;
import com.slsmart.tenant.service.StoreService;
import jakarta.persistence.criteria.Join;
import jakarta.persistence.criteria.Predicate;
import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Gestão de usuários da empresa. Regras:
 * <ul>
 *   <li>quem não é proprietário só concede papéis, permissões e lojas que ele próprio possui
 *       (sem escalada de privilégio) e não altera proprietários;</li>
 *   <li>a empresa mantém sempre ao menos um proprietário ativo;</li>
 *   <li>ninguém desativa a si mesmo;</li>
 *   <li>desativação e redefinição de senha encerram as sessões do usuário.</li>
 * </ul>
 */
@Service
public class UserService {

    static final String ENTITY = "USER";
    static final String RESOURCE = "Usuário";
    private static final Map<String, String> SORTS = Map.of(
            "fullName", "fullName", "email", "email", "createdAt", "createdAt", "status", "status");

    private final AppUserRepository repository;
    private final AccessCatalogService catalog;
    private final StoreService storeService;
    private final RefreshTokenService refreshTokens;
    private final PasswordEncoder passwordEncoder;
    private final PasswordPolicy passwordPolicy;
    private final CrossTenantGuard crossTenantGuard;
    private final UserMapper mapper;
    private final ApplicationEventPublisher events;
    private final Clock clock;
    private final UsageLimitService usageLimits;

    @SuppressWarnings("java:S107")
    public UserService(AppUserRepository repository, AccessCatalogService catalog, StoreService storeService,
                       RefreshTokenService refreshTokens, PasswordEncoder passwordEncoder,
                       PasswordPolicy passwordPolicy, CrossTenantGuard crossTenantGuard, UserMapper mapper,
                       ApplicationEventPublisher events, Clock clock, UsageLimitService usageLimits) {
        this.repository = repository;
        this.catalog = catalog;
        this.storeService = storeService;
        this.refreshTokens = refreshTokens;
        this.passwordEncoder = passwordEncoder;
        this.passwordPolicy = passwordPolicy;
        this.crossTenantGuard = crossTenantGuard;
        this.mapper = mapper;
        this.events = events;
        this.clock = clock;
        this.usageLimits = usageLimits;
    }

    @Transactional(readOnly = true)
    public PageResponse<UserResponse> list(UserFilter filter, Pageable pageable) {
        UUID tenantId = TenantContext.requireTenantId();
        Pageable page = Pageables.sanitize(pageable, SORTS, Sort.by("fullName"));
        Instant now = clock.instant();
        return PageResponse.of(repository.findAll(specification(tenantId, filter), page), user -> toResponse(user, now));
    }

    @Transactional(readOnly = true)
    public UserResponse get(UUID id) {
        return toResponse(load(id), clock.instant());
    }

    @Transactional
    public UserResponse create(UserCreateRequest request) {
        UUID tenantId = TenantContext.requireTenantId();
        usageLimits.assertCanCreateUser(tenantId);
        AuthenticatedPrincipal actor = CurrentPrincipal.require();
        String email = Normalizers.email(request.email());
        Map<String, PermissionEffect> overrides = normalizeOverrides(request.permissionOverrides());
        Set<UUID> storeIds = validateAccess(tenantId, request.roles(), overrides, request.storeIds());
        ensureCanAssign(actor, request.roles(), overrides, storeIds);
        ensureEmailAvailable(email, null);
        passwordPolicy.validate(request.password(), email, "password");

        AppUser user = new AppUser(tenantId, email, request.fullName().trim(), Normalizers.phone(request.phone()),
                new LoginCredentials(passwordEncoder.encode(request.password()), true, clock.instant()));
        user.assignAccess(request.roles(), overrides, storeIds);
        user.updatePosSettings(request.maxDiscountPercent(), encodePin(request.operationPin()));
        AppUser saved = repository.saveAndFlush(user);
        UserResponse response = toResponse(saved, clock.instant());
        events.publishEvent(AuditEvent.of(AuditActions.USER_CREATED).entity(ENTITY, saved.getId())
                .change(null, response).build());
        return response;
    }

    @Transactional
    public UserResponse update(UUID id, UserUpdateRequest request) {
        AppUser user = load(id);
        AuthenticatedPrincipal actor = CurrentPrincipal.require();
        Versions.ensure(user, request.version());
        ensureCanManage(actor, user);
        Map<String, PermissionEffect> overrides = normalizeOverrides(request.permissionOverrides());
        Set<UUID> storeIds = validateAccess(user.getTenantId(), request.roles(), overrides, request.storeIds());
        ensureCanAssign(actor, request.roles(), overrides, storeIds);
        if (user.isOwner() && user.isActive() && !request.roles().contains(AppUser.OWNER_ROLE)) {
            ensureAnotherActiveOwner(user.getTenantId());
        }
        Instant now = clock.instant();
        UserResponse before = toResponse(user, now);
        user.updateProfile(request.fullName().trim(), Normalizers.phone(request.phone()));
        user.assignAccess(request.roles(), overrides, storeIds);
        String pinHash = request.operationPin() == null ? user.getOperationPinHash()
                : encodePin(request.operationPin());
        user.updatePosSettings(request.maxDiscountPercent(), pinHash);
        UserResponse after = toResponse(repository.saveAndFlush(user), now);
        events.publishEvent(AuditEvent.of(AuditActions.USER_UPDATED).entity(ENTITY, id).change(before, after).build());
        return after;
    }

    @Transactional
    public UserResponse activate(UUID id) {
        AppUser user = load(id);
        ensureCanManage(CurrentPrincipal.require(), user);
        if (!user.isActive()) {
            usageLimits.assertCanCreateUser(user.getTenantId());
            user.activate();
            events.publishEvent(AuditEvent.of(AuditActions.USER_ACTIVATED).entity(ENTITY, id).build());
        }
        return toResponse(repository.saveAndFlush(user), clock.instant());
    }

    @Transactional
    public UserResponse deactivate(UUID id, String reason) {
        AppUser user = load(id);
        AuthenticatedPrincipal actor = CurrentPrincipal.require();
        if (user.getId().equals(actor.subjectId())) {
            throw new BusinessRuleException("Você não pode desativar o seu próprio usuário.");
        }
        ensureCanManage(actor, user);
        if (user.isActive()) {
            if (user.isOwner()) {
                ensureAnotherActiveOwner(user.getTenantId());
            }
            user.deactivate();
            refreshTokens.revokeAll(PrincipalType.USER, user.getId(), RevocationReason.ACCESS_REVOKED);
            events.publishEvent(AuditEvent.of(AuditActions.USER_DEACTIVATED).entity(ENTITY, id)
                    .reason(Normalizers.text(reason)).build());
        }
        return toResponse(repository.saveAndFlush(user), clock.instant());
    }

    /** Define uma senha provisória (troca obrigatória no próximo acesso) e encerra as sessões do usuário. */
    @Transactional
    public UserResponse resetPassword(UUID id, String newPassword) {
        AppUser user = load(id);
        ensureCanManage(CurrentPrincipal.require(), user);
        passwordPolicy.validate(newPassword, user.getEmail(), "newPassword");
        user.getCredentials().changePassword(passwordEncoder.encode(newPassword), true, clock.instant());
        refreshTokens.revokeAll(PrincipalType.USER, user.getId(), RevocationReason.PASSWORD_CHANGED);
        events.publishEvent(AuditEvent.of(AuditActions.PASSWORD_RESET).entity(ENTITY, id).build());
        return toResponse(repository.saveAndFlush(user), clock.instant());
    }

    /** Cria o proprietário inicial de uma empresa recém-cadastrada (modo sistema, cadastro da plataforma). */
    @Transactional
    public UUID createOwner(UUID tenantId, OwnerRequest request) {
        usageLimits.assertCanCreateUser(tenantId);
        String email = Normalizers.email(request.email());
        ensureEmailAvailable(email, null);
        passwordPolicy.validate(request.password(), email, "owner.password");
        AppUser owner = new AppUser(tenantId, email, request.fullName().trim(), Normalizers.phone(request.phone()),
                new LoginCredentials(passwordEncoder.encode(request.password()), true, clock.instant()));
        owner.assignAccess(Set.of(AppUser.OWNER_ROLE), Map.of(), Set.of());
        AppUser saved = repository.saveAndFlush(owner);
        events.publishEvent(AuditEvent.of(AuditActions.USER_CREATED).entity(ENTITY, saved.getId())
                .change(null, toResponse(saved, clock.instant())).tenant(tenantId).build());
        return saved.getId();
    }

    // ---- Regras ---------------------------------------------------------------------------------

    private AppUser load(UUID id) {
        UUID tenantId = TenantContext.requireTenantId();
        return repository.findByIdAndTenantId(id, tenantId)
                .orElseThrow(() -> crossTenantGuard.notFound(ENTITY, id, RESOURCE));
    }

    private Set<UUID> validateAccess(UUID tenantId, Set<String> roles, Map<String, PermissionEffect> overrides,
                                     Set<UUID> storeIds) {
        List<ErrorDetail> errors = new ArrayList<>();
        roles.stream().filter(role -> !catalog.isKnownRole(role))
                .forEach(role -> errors.add(new ErrorDetail("roles", "Papel desconhecido: " + role, "UnknownRole")));
        overrides.keySet().stream().filter(code -> !catalog.isKnownPermission(code))
                .forEach(code -> errors.add(new ErrorDetail("permissionOverrides",
                        "Permissão desconhecida: " + code, "UnknownPermission")));
        boolean owner = roles.contains(AppUser.OWNER_ROLE);
        if (!owner && storeIds.isEmpty()) {
            errors.add(new ErrorDetail("storeIds", "Selecione ao menos uma loja.", "NotEmpty"));
        }
        if (!errors.isEmpty()) {
            throw new ApiException(ErrorCode.VALIDATION_ERROR, "Um ou mais campos estão inválidos.", errors);
        }
        if (owner) {
            return Set.of();
        }
        storeService.requireStoresOfTenant(tenantId, storeIds);
        return Set.copyOf(storeIds);
    }

    /** Impede que um usuário conceda mais acesso do que possui. */
    private void ensureCanAssign(AuthenticatedPrincipal actor, Set<String> roles,
                                 Map<String, PermissionEffect> overrides, Set<UUID> storeIds) {
        if (actor.hasRole(AppUser.OWNER_ROLE)) {
            return;
        }
        if (roles.contains(AppUser.OWNER_ROLE)) {
            throw new AccessDeniedException("Somente proprietários podem conceder o papel de proprietário.");
        }
        Set<String> granted = catalog.effectivePermissions(roles, overrides);
        if (!actor.permissions().containsAll(granted)) {
            throw new AccessDeniedException("Permissões acima das do usuário que concede.");
        }
        if (!actor.storeIds().containsAll(storeIds)) {
            throw new AccessDeniedException("Lojas fora do alcance do usuário que concede.");
        }
    }

    private static void ensureCanManage(AuthenticatedPrincipal actor, AppUser target) {
        if (target.isOwner() && !actor.hasRole(AppUser.OWNER_ROLE)) {
            throw new AccessDeniedException("Somente proprietários podem alterar proprietários.");
        }
    }

    private void ensureAnotherActiveOwner(UUID tenantId) {
        if (repository.countActiveOwners(tenantId) <= 1) {
            throw new BusinessRuleException("A empresa precisa manter ao menos um proprietário ativo.");
        }
    }

    private void ensureEmailAvailable(String email, UUID ignoreUserId) {
        if (repository.emailInUse(email, ignoreUserId)) {
            throw new ApiException(ErrorCode.DUPLICATE_VALUE, "Este e-mail já está em uso.",
                    List.of(new ErrorDetail("email", "E-mail já cadastrado.", "Unique")));
        }
    }

    private static Map<String, PermissionEffect> normalizeOverrides(Map<String, PermissionEffect> overrides) {
        return overrides == null ? Map.of() : Map.copyOf(overrides);
    }

    private String encodePin(String pin) {
        String value = Normalizers.text(pin);
        return value == null ? null : passwordEncoder.encode(value);
    }

    private UserResponse toResponse(AppUser user, Instant now) {
        return mapper.toResponse(user, catalog.effectivePermissions(user.roleCodes(), user.overrides()), now);
    }

    private static Specification<AppUser> specification(UUID tenantId, UserFilter filter) {
        return (root, query, cb) -> {
            List<Predicate> predicates = new ArrayList<>();
            predicates.add(cb.equal(root.get("tenantId"), tenantId));
            String search = Normalizers.text(filter.search());
            if (search != null) {
                String pattern = "%" + search.toLowerCase(Locale.ROOT) + "%";
                predicates.add(cb.or(cb.like(cb.lower(root.get("fullName")), pattern),
                        cb.like(root.get("email"), pattern)));
            }
            if (filter.status() != null) {
                predicates.add(cb.equal(root.get("status"), filter.status()));
            }
            if (filter.role() != null && !filter.role().isBlank()) {
                Join<Object, Object> roles = root.join("roles");
                predicates.add(cb.equal(roles.get("roleCode"), filter.role().trim()));
            }
            if (filter.storeId() != null) {
                Join<Object, Object> stores = root.join("stores");
                predicates.add(cb.equal(stores.get("storeId"), filter.storeId()));
            }
            if (query != null) {
                query.distinct(true);
            }
            return cb.and(predicates.toArray(Predicate[]::new));
        };
    }
}
