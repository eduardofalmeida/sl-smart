package com.slsmart.catalog.service;

import com.slsmart.catalog.domain.DiscountType;
import com.slsmart.catalog.domain.PriceRule;
import com.slsmart.catalog.domain.PriceRuleTarget;
import com.slsmart.catalog.domain.PriceSchedule;
import com.slsmart.catalog.dto.PriceRuleFilter;
import com.slsmart.catalog.dto.PriceRuleRequest;
import com.slsmart.catalog.dto.PriceRuleResponse;
import com.slsmart.catalog.repository.CategoryRepository;
import com.slsmart.catalog.repository.PriceRuleRepository;
import com.slsmart.catalog.repository.ProductRepository;
import com.slsmart.catalog.repository.ProductSpecifications;
import com.slsmart.catalog.repository.ProductVariantRepository;
import com.slsmart.identity.domain.AppUser;
import com.slsmart.shared.audit.AuditActions;
import com.slsmart.shared.audit.AuditEvent;
import com.slsmart.shared.domain.Versions;
import com.slsmart.shared.exception.ApiException;
import com.slsmart.shared.exception.ErrorCode;
import com.slsmart.shared.exception.ErrorDetail;
import com.slsmart.shared.security.AuthenticatedPrincipal;
import com.slsmart.shared.security.CurrentPrincipal;
import com.slsmart.shared.tenant.CrossTenantGuard;
import com.slsmart.shared.tenant.TenantContext;
import com.slsmart.shared.validation.Normalizers;
import com.slsmart.shared.web.PageResponse;
import com.slsmart.shared.web.Pageables;
import com.slsmart.tenant.service.StoreService;
import jakarta.persistence.criteria.Join;
import jakarta.persistence.criteria.JoinType;
import jakarta.persistence.criteria.Predicate;
import jakarta.persistence.criteria.Root;
import jakarta.persistence.criteria.Subquery;
import java.math.BigDecimal;
import java.time.DayOfWeek;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Promoções e happy hour. Regras: percentual entre 0 e 100 (exclusivo/inclusivo), desconto em valor
 * maior que zero, preço fixo não negativo; período e janela de horário consistentes; alvos do próprio
 * tenant; quem não é proprietário só cria e altera promoções restritas às lojas a que tem acesso
 * (promoções para todas as lojas exigem o proprietário).
 */
@Service
public class PriceRuleService {

    static final String ENTITY = "PRICE_RULE";
    static final String RESOURCE = "Promoção";
    private static final Map<String, String> SORTS = Map.of("name", "name", "createdAt", "createdAt",
            "startDate", "startDate");
    private static final BigDecimal HUNDRED = BigDecimal.valueOf(100);

    private final PriceRuleRepository repository;
    private final ProductRepository productRepository;
    private final ProductVariantRepository variantRepository;
    private final CategoryRepository categoryRepository;
    private final StoreService storeService;
    private final CrossTenantGuard crossTenantGuard;
    private final ApplicationEventPublisher events;

    public PriceRuleService(PriceRuleRepository repository, ProductRepository productRepository,
                            ProductVariantRepository variantRepository, CategoryRepository categoryRepository,
                            StoreService storeService, CrossTenantGuard crossTenantGuard,
                            ApplicationEventPublisher events) {
        this.repository = repository;
        this.productRepository = productRepository;
        this.variantRepository = variantRepository;
        this.categoryRepository = categoryRepository;
        this.storeService = storeService;
        this.crossTenantGuard = crossTenantGuard;
        this.events = events;
    }

    /** Proprietários veem todas; demais usuários veem as promoções de todas as lojas e as de suas lojas. */
    @Transactional(readOnly = true)
    public PageResponse<PriceRuleResponse> list(PriceRuleFilter filter, Pageable pageable) {
        UUID tenantId = TenantContext.requireTenantId();
        AuthenticatedPrincipal actor = CurrentPrincipal.require();
        Pageable page = Pageables.sanitize(pageable, SORTS, Sort.by("name"));
        return PageResponse.of(repository.findAll(specification(tenantId, filter, actor), page), this::toResponse);
    }

    @Transactional(readOnly = true)
    public PriceRuleResponse get(UUID id) {
        PriceRule rule = load(id);
        ensureVisible(rule, CurrentPrincipal.require());
        return toResponse(rule);
    }

    @Transactional
    public PriceRuleResponse create(PriceRuleRequest request) {
        UUID tenantId = TenantContext.requireTenantId();
        AuthenticatedPrincipal actor = CurrentPrincipal.require();
        Set<UUID> storeIds = validateStores(tenantId, request.storeIds(), actor);
        PriceSchedule schedule = validate(request);
        List<PriceRule.TargetRef> targets = validateTargets(tenantId, request.targets());

        PriceRule rule = new PriceRule(tenantId);
        rule.update(request.name().trim(), Normalizers.text(request.description()), request.discountType(),
                request.discountValue(), schedule);
        rule.replaceTargets(targets);
        rule.replaceStores(storeIds);
        PriceRule saved = repository.saveAndFlush(rule);
        PriceRuleResponse response = toResponse(saved);
        events.publishEvent(AuditEvent.of(AuditActions.PRICE_RULE_CREATED).entity(ENTITY, saved.getId())
                .change(null, response).build());
        return response;
    }

    @Transactional
    public PriceRuleResponse update(UUID id, PriceRuleRequest request) {
        PriceRule rule = load(id);
        AuthenticatedPrincipal actor = CurrentPrincipal.require();
        Versions.ensure(rule, request.version());
        ensureManageable(rule, actor);
        Set<UUID> storeIds = validateStores(rule.getTenantId(), request.storeIds(), actor);
        PriceSchedule schedule = validate(request);
        List<PriceRule.TargetRef> targets = validateTargets(rule.getTenantId(), request.targets());

        PriceRuleResponse before = toResponse(rule);
        rule.update(request.name().trim(), Normalizers.text(request.description()), request.discountType(),
                request.discountValue(), schedule);
        rule.replaceTargets(targets);
        rule.replaceStores(storeIds);
        PriceRuleResponse after = toResponse(repository.saveAndFlush(rule));
        events.publishEvent(AuditEvent.of(AuditActions.PRICE_RULE_UPDATED).entity(ENTITY, id)
                .change(before, after).build());
        return after;
    }

    @Transactional
    public PriceRuleResponse activate(UUID id) {
        PriceRule rule = load(id);
        ensureManageable(rule, CurrentPrincipal.require());
        if (!rule.isActive()) {
            rule.activate();
            events.publishEvent(AuditEvent.of(AuditActions.PRICE_RULE_ACTIVATED).entity(ENTITY, id).build());
        }
        return toResponse(repository.saveAndFlush(rule));
    }

    @Transactional
    public PriceRuleResponse deactivate(UUID id, String reason) {
        PriceRule rule = load(id);
        ensureManageable(rule, CurrentPrincipal.require());
        if (rule.isActive()) {
            rule.deactivate();
            events.publishEvent(AuditEvent.of(AuditActions.PRICE_RULE_DEACTIVATED).entity(ENTITY, id)
                    .reason(Normalizers.text(reason)).build());
        }
        return toResponse(repository.saveAndFlush(rule));
    }

    // ---- Regras ---------------------------------------------------------------------------------

    private PriceRule load(UUID id) {
        return repository.findByIdAndTenantId(id, TenantContext.requireTenantId())
                .orElseThrow(() -> crossTenantGuard.notFound(ENTITY, id, RESOURCE));
    }

    private static boolean isOwner(AuthenticatedPrincipal actor) {
        return actor.hasRole(AppUser.OWNER_ROLE);
    }

    private static void ensureVisible(PriceRule rule, AuthenticatedPrincipal actor) {
        Set<UUID> stores = rule.storeIds();
        if (!isOwner(actor) && !stores.isEmpty() && stores.stream().noneMatch(actor.storeIds()::contains)) {
            throw new AccessDeniedException("Promoção de lojas sem acesso");
        }
    }

    private static void ensureManageable(PriceRule rule, AuthenticatedPrincipal actor) {
        if (isOwner(actor)) {
            return;
        }
        Set<UUID> stores = rule.storeIds();
        if (stores.isEmpty() || !actor.storeIds().containsAll(stores)) {
            throw new AccessDeniedException("Promoção abrange lojas sem acesso");
        }
    }

    private Set<UUID> validateStores(UUID tenantId, List<UUID> requested, AuthenticatedPrincipal actor) {
        Set<UUID> storeIds = requested == null ? Set.of() : new LinkedHashSet<>(requested);
        if (!isOwner(actor)) {
            if (storeIds.isEmpty()) {
                throw new ApiException(ErrorCode.VALIDATION_ERROR, "Um ou mais campos estão inválidos.",
                        List.of(new ErrorDetail("storeIds",
                                "Selecione as lojas. Somente o proprietário cria promoções para todas as lojas.",
                                "NotEmpty")));
            }
            if (!actor.storeIds().containsAll(storeIds)) {
                throw new AccessDeniedException("Loja sem acesso");
            }
        }
        storeService.requireStoresOfTenant(tenantId, storeIds);
        return storeIds;
    }

    private static PriceSchedule validate(PriceRuleRequest request) {
        List<ErrorDetail> errors = new ArrayList<>();
        DiscountType type = request.discountType();
        BigDecimal value = request.discountValue();
        if (type == DiscountType.PERCENT && (value.signum() <= 0 || value.compareTo(HUNDRED) > 0)) {
            errors.add(new ErrorDetail("discountValue", "O percentual deve estar entre 0,01 e 100.", "Range"));
        }
        if (type == DiscountType.AMOUNT && value.signum() <= 0) {
            errors.add(new ErrorDetail("discountValue", "Informe um desconto maior que zero.", "Positive"));
        }
        if (request.startDate() != null && request.endDate() != null && request.endDate().isBefore(request.startDate())) {
            errors.add(new ErrorDetail("endDate", "A data final deve ser igual ou posterior à inicial.", "Range"));
        }
        if ((request.startTime() == null) != (request.endTime() == null)) {
            errors.add(new ErrorDetail(request.startTime() == null ? "startTime" : "endTime",
                    "Informe o início e o fim do horário.", "Pair"));
        } else if (request.startTime() != null && request.startTime().equals(request.endTime())) {
            errors.add(new ErrorDetail("endTime", "O fim do horário deve ser diferente do início.", "Range"));
        }
        if (!errors.isEmpty()) {
            throw new ApiException(ErrorCode.VALIDATION_ERROR, "Um ou mais campos estão inválidos.", errors);
        }
        int mask = request.daysOfWeek() == null || request.daysOfWeek().isEmpty()
                ? PriceSchedule.ALL_DAYS : PriceSchedule.mask(request.daysOfWeek());
        return new PriceSchedule(request.startDate(), request.endDate(), mask,
                truncate(request.startTime()), truncate(request.endTime()));
    }

    private static LocalTime truncate(LocalTime time) {
        return time == null ? null : time.withSecond(0).withNano(0);
    }

    private List<PriceRule.TargetRef> validateTargets(UUID tenantId, List<PriceRuleRequest.Target> targets) {
        Map<PriceRuleTarget.Kind, Set<UUID>> ids = new HashMap<>();
        Set<PriceRule.TargetRef> unique = new LinkedHashSet<>();
        for (PriceRuleRequest.Target target : targets) {
            ids.computeIfAbsent(target.kind(), k -> new HashSet<>()).add(target.id());
            unique.add(new PriceRule.TargetRef(target.kind(), target.id()));
        }
        Set<UUID> found = new HashSet<>();
        Set<UUID> variants = ids.getOrDefault(PriceRuleTarget.Kind.VARIANT, Set.of());
        if (!variants.isEmpty()) {
            variantRepository.findRefs(tenantId, variants).forEach(ref -> found.add(ref.variantId()));
        }
        Set<UUID> products = ids.getOrDefault(PriceRuleTarget.Kind.PRODUCT, Set.of());
        if (!products.isEmpty()) {
            productRepository.findAllByTenantIdAndIdIn(tenantId, products).forEach(p -> found.add(p.getId()));
        }
        Set<UUID> categories = ids.getOrDefault(PriceRuleTarget.Kind.CATEGORY, Set.of());
        if (!categories.isEmpty()) {
            categoryRepository.findAllByTenantIdAndIdIn(tenantId, categories).forEach(c -> found.add(c.getId()));
        }
        List<ErrorDetail> errors = new ArrayList<>();
        for (int i = 0; i < targets.size(); i++) {
            if (!found.contains(targets.get(i).id())) {
                errors.add(new ErrorDetail("targets[" + i + "].id", "Item não encontrado.", "NotFound"));
            }
        }
        if (!errors.isEmpty()) {
            throw new ApiException(ErrorCode.VALIDATION_ERROR, "Um ou mais campos estão inválidos.", errors);
        }
        return List.copyOf(unique);
    }

    private Specification<PriceRule> specification(UUID tenantId, PriceRuleFilter filter, AuthenticatedPrincipal actor) {
        return (root, query, cb) -> {
            List<Predicate> predicates = new ArrayList<>();
            predicates.add(cb.equal(root.get("tenantId"), tenantId));
            String pattern = ProductSpecifications.likePattern(filter.search());
            if (pattern != null) {
                predicates.add(cb.like(cb.lower(root.get("name")), pattern));
            }
            if (filter.active() != null) {
                predicates.add(cb.equal(root.get("active"), filter.active()));
            }
            if (!isOwner(actor)) {
                Set<UUID> accessible = actor.storeIds().isEmpty() ? Set.of(new UUID(0L, 0L)) : actor.storeIds();
                Subquery<UUID> sub = query.subquery(UUID.class);
                Root<PriceRule> subRoot = sub.from(PriceRule.class);
                Join<Object, Object> stores = subRoot.join("stores", JoinType.INNER);
                sub.select(subRoot.get("id")).where(stores.get("storeId").in(accessible));
                predicates.add(cb.or(cb.isEmpty(root.get("stores")), root.get("id").in(sub)));
            }
            return cb.and(predicates.toArray(Predicate[]::new));
        };
    }

    private PriceRuleResponse toResponse(PriceRule rule) {
        UUID tenantId = rule.getTenantId();
        Map<UUID, String> names = targetNames(tenantId, rule);
        List<PriceRuleResponse.Target> targets = rule.getTargets().stream()
                .map(t -> new PriceRuleResponse.Target(t.kind(), t.targetId(), names.get(t.targetId())))
                .sorted((a, b) -> String.valueOf(a.name()).compareToIgnoreCase(String.valueOf(b.name())))
                .toList();
        List<DayOfWeek> days = List.copyOf(PriceSchedule.days(rule.getDaysOfWeek()));
        return new PriceRuleResponse(rule.getId(), rule.getName(), rule.getDescription(), rule.getDiscountType(),
                rule.getDiscountValue(), rule.getStartDate(), rule.getEndDate(), days, rule.getStartTime(),
                rule.getEndTime(), rule.isActive(), targets, rule.storeIds().isEmpty(),
                storeService.summaries(tenantId, rule.storeIds()), rule.getCreatedAt(), rule.getUpdatedAt(),
                rule.getVersion());
    }

    private Map<UUID, String> targetNames(UUID tenantId, PriceRule rule) {
        Map<PriceRuleTarget.Kind, Set<UUID>> ids = rule.getTargets().stream().collect(Collectors.groupingBy(
                PriceRuleTarget::kind, Collectors.mapping(PriceRuleTarget::targetId, Collectors.toSet())));
        Map<UUID, String> names = new HashMap<>();
        Set<UUID> variants = ids.getOrDefault(PriceRuleTarget.Kind.VARIANT, Set.of());
        if (!variants.isEmpty()) {
            variantRepository.findRefs(tenantId, variants).forEach(ref -> names.put(ref.variantId(), ref.displayName()));
        }
        Set<UUID> products = ids.getOrDefault(PriceRuleTarget.Kind.PRODUCT, Set.of());
        if (!products.isEmpty()) {
            productRepository.findAllByTenantIdAndIdIn(tenantId, products)
                    .forEach(p -> names.put(p.getId(), p.getName()));
        }
        Set<UUID> categories = ids.getOrDefault(PriceRuleTarget.Kind.CATEGORY, Set.of());
        if (!categories.isEmpty()) {
            categoryRepository.findAllByTenantIdAndIdIn(tenantId, categories)
                    .forEach(c -> names.put(c.getId(), c.getName()));
        }
        return names;
    }
}
