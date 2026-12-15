package com.slsmart.audit.service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.slsmart.audit.PlatformAuditCatalog;
import com.slsmart.audit.domain.AuditLog;
import com.slsmart.audit.dto.AuditLogFilter;
import com.slsmart.audit.dto.AuditLogResponse;
import com.slsmart.audit.dto.PlatformAuditEntry;
import com.slsmart.audit.mapper.AuditLogMapper;
import com.slsmart.audit.repository.AuditLogRepository;
import com.slsmart.shared.audit.AuditEvent;
import com.slsmart.shared.security.AuthenticatedPrincipal;
import com.slsmart.shared.security.CurrentPrincipal;
import com.slsmart.shared.security.PrincipalType;
import com.slsmart.shared.tenant.StoreContext;
import com.slsmart.shared.tenant.TenantContext;
import com.slsmart.shared.web.PageResponse;
import com.slsmart.shared.web.Pageables;
import com.slsmart.tenant.domain.Tenant;
import com.slsmart.tenant.repository.TenantRepository;
import jakarta.persistence.criteria.Predicate;
import jakarta.servlet.http.HttpServletRequest;
import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import org.slf4j.MDC;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

@Service
public class AuditService {

    static final String ACTOR_ANONYMOUS = "ANONYMOUS";
    private static final Map<String, String> SORTS = Map.of("createdAt", "createdAt", "action", "action");

    private final AuditLogRepository repository;
    private final AuditLogMapper mapper;
    private final TenantRepository tenants;
    private final ObjectMapper objectMapper;
    private final Clock clock;

    public AuditService(AuditLogRepository repository, AuditLogMapper mapper, TenantRepository tenants,
                        ObjectMapper objectMapper, Clock clock) {
        this.repository = repository;
        this.mapper = mapper;
        this.tenants = tenants;
        this.objectMapper = objectMapper;
        this.clock = clock;
    }

    /** Grava na transação corrente: o registro só persiste se a operação auditada for confirmada. */
    @Transactional
    public void record(AuditEvent event) {
        repository.save(toEntity(event));
    }

    /** Grava em transação própria: persiste mesmo que a operação em andamento seja revertida. */
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void recordIndependently(AuditEvent event) {
        repository.save(toEntity(event));
    }

    @Transactional(readOnly = true)
    public PageResponse<AuditLogResponse> search(AuditLogFilter filter, Pageable pageable) {
        UUID tenantId = TenantContext.requireTenantId();
        Pageable page = Pageables.sanitize(pageable, SORTS, Sort.by(Sort.Direction.DESC, "createdAt"));
        return PageResponse.of(repository.findAll(specification(tenantId, filter), page), mapper::toResponse);
    }

    /** Histórico administrativo de uma empresa. Exige modo sistema; não devolve o JSON bruto. */
    @Transactional(readOnly = true)
    public PageResponse<PlatformAuditEntry> companyHistory(UUID tenantId, Pageable pageable) {
        requireSystem();
        Pageable page = Pageables.sanitize(pageable, SORTS, Sort.by(Sort.Direction.DESC, "createdAt"));
        var found = repository.findAll(companyHistoryOf(tenantId), page);
        Map<UUID, String> names = tradeNames(found);
        return PageResponse.of(found, log -> toEntry(log, names));
    }

    /**
     * Auditoria da plataforma: ações da plataforma ou qualquer fato do administrador da plataforma.
     * A edição feita pelo proprietário da empresa não entra.
     */
    @Transactional(readOnly = true)
    public PageResponse<PlatformAuditEntry> platformFeed(Pageable pageable) {
        requireSystem();
        Pageable page = Pageables.sanitize(pageable, SORTS, Sort.by(Sort.Direction.DESC, "createdAt"));
        var found = repository.findAll(platformFeedSpec(), page);
        Map<UUID, String> names = tradeNames(found);
        return PageResponse.of(found, log -> toEntry(log, names));
    }

    private static void requireSystem() {
        if (!TenantContext.isSystem()) {
            throw new IllegalStateException("Consulta de auditoria da plataforma exige modo sistema.");
        }
    }

    private Map<UUID, String> tradeNames(Page<AuditLog> found) {
        Set<UUID> ids = found.stream().map(AuditLog::getTenantId).filter(Objects::nonNull).collect(Collectors.toSet());
        if (ids.isEmpty()) {
            return Map.of();
        }
        return tenants.findAllById(ids).stream()
                .collect(Collectors.toMap(Tenant::getId, Tenant::getTradeName));
    }

    private static PlatformAuditEntry toEntry(AuditLog log, Map<UUID, String> names) {
        return new PlatformAuditEntry(log.getId(), log.getCreatedAt(), log.getAction(), log.getActorType(),
                log.getActorEmail(), log.getEntityType(), log.getEntityId(), log.getTenantId(),
                log.getTenantId() == null ? null : names.get(log.getTenantId()), log.getReason());
    }

    private static Specification<AuditLog> companyHistoryOf(UUID tenantId) {
        return (root, query, cb) -> cb.and(cb.equal(root.get("tenantId"), tenantId),
                root.get("action").in(PlatformAuditCatalog.COMPANY_FILE));
    }

    private static Specification<AuditLog> platformFeedSpec() {
        return (root, query, cb) -> cb.or(root.get("action").in(PlatformAuditCatalog.PLATFORM),
                cb.equal(root.get("actorType"), PrincipalType.PLATFORM_ADMIN.name()));
    }

    AuditLog toEntity(AuditEvent event) {
        AuditEvent.AuditActor actor = event.actor() != null ? event.actor() : currentActor();
        UUID tenantId = event.tenantId() != null ? event.tenantId() : TenantContext.currentTenantId().orElse(null);
        return new AuditLog(UUID.randomUUID(), tenantId, StoreContext.currentStoreId().orElse(null),
                actor.type(), actor.id(), truncate(actor.email(), 254), truncate(event.action(), 60),
                truncate(event.entityType(), 60), truncate(event.entityId(), 64),
                toJson(event.oldValue()), toJson(event.newValue()), truncate(event.reason(), 500),
                truncate(MDC.get("requestId"), 64), clientIp(), Instant.now(clock));
    }

    private static AuditEvent.AuditActor currentActor() {
        return CurrentPrincipal.get()
                .map(AuditService::actorOf)
                .orElseGet(() -> new AuditEvent.AuditActor(ACTOR_ANONYMOUS, null, null));
    }

    private static AuditEvent.AuditActor actorOf(AuthenticatedPrincipal principal) {
        return new AuditEvent.AuditActor(principal.type().name(), principal.subjectId(), null);
    }

    private String toJson(Object value) {
        if (value == null) {
            return null;
        }
        try {
            return objectMapper.writeValueAsString(value);
        } catch (JsonProcessingException ex) {
            throw new IllegalStateException("Falha ao serializar valor de auditoria.", ex);
        }
    }

    private static String clientIp() {
        if (RequestContextHolder.getRequestAttributes() instanceof ServletRequestAttributes attributes) {
            HttpServletRequest request = attributes.getRequest();
            return truncate(request.getRemoteAddr(), 45);
        }
        return null;
    }

    private static String truncate(String value, int max) {
        return value == null || value.length() <= max ? value : value.substring(0, max);
    }

    private static Specification<AuditLog> specification(UUID tenantId, AuditLogFilter filter) {
        return (root, query, cb) -> {
            List<Predicate> predicates = new ArrayList<>();
            predicates.add(cb.equal(root.get("tenantId"), tenantId));
            if (filter.action() != null && !filter.action().isBlank()) {
                predicates.add(cb.equal(root.get("action"), filter.action().trim()));
            }
            if (filter.entityType() != null && !filter.entityType().isBlank()) {
                predicates.add(cb.equal(root.get("entityType"), filter.entityType().trim()));
            }
            if (filter.entityId() != null && !filter.entityId().isBlank()) {
                predicates.add(cb.equal(root.get("entityId"), filter.entityId().trim()));
            }
            if (filter.actorId() != null) {
                predicates.add(cb.equal(root.get("actorId"), filter.actorId()));
            }
            if (filter.storeId() != null) {
                predicates.add(cb.equal(root.get("storeId"), filter.storeId()));
            }
            if (filter.from() != null) {
                predicates.add(cb.greaterThanOrEqualTo(root.get("createdAt"), filter.from()));
            }
            if (filter.to() != null) {
                predicates.add(cb.lessThan(root.get("createdAt"), filter.to()));
            }
            return cb.and(predicates.toArray(Predicate[]::new));
        };
    }
}
