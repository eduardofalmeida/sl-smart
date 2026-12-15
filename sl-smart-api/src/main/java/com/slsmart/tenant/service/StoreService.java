package com.slsmart.tenant.service;

import com.slsmart.media.domain.ImageFormat;
import com.slsmart.media.domain.ImageSize;
import com.slsmart.media.service.MediaService;
import com.slsmart.shared.audit.AuditActions;
import com.slsmart.shared.audit.AuditEvent;
import com.slsmart.shared.domain.Versions;
import com.slsmart.shared.dto.AddressMapper;
import com.slsmart.shared.exception.ApiException;
import com.slsmart.shared.exception.BusinessRuleException;
import com.slsmart.shared.exception.ErrorCode;
import com.slsmart.shared.exception.ErrorDetail;
import com.slsmart.shared.tenant.CrossTenantGuard;
import com.slsmart.shared.tenant.StoreAccessVerifier;
import com.slsmart.shared.tenant.TenantContext;
import com.slsmart.shared.validation.CnpjValidator;
import com.slsmart.shared.validation.Normalizers;
import com.slsmart.tenant.domain.Store;
import com.slsmart.tenant.dto.StoreRequest;
import com.slsmart.tenant.dto.StoreResponse;
import com.slsmart.tenant.dto.StoreSummary;
import com.slsmart.tenant.mapper.TenantMapper;
import com.slsmart.billing.service.UsageLimitService;
import com.slsmart.tenant.repository.StoreRepository;
import java.time.ZoneId;
import java.util.Collection;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class StoreService implements StoreAccessVerifier {

    public static final String DEFAULT_TIMEZONE = "America/Sao_Paulo";
    static final String ENTITY = "STORE";
    static final String RESOURCE = "Loja";
    private static final int MAX_SLUG_ATTEMPTS = 50;

    private final StoreRepository repository;
    private final TenantMapper mapper;
    private final AddressMapper addressMapper;
    private final MediaService mediaService;
    private final CrossTenantGuard crossTenantGuard;
    private final ApplicationEventPublisher events;
    private final UsageLimitService usageLimits;

    public StoreService(StoreRepository repository, TenantMapper mapper, AddressMapper addressMapper,
                        MediaService mediaService, CrossTenantGuard crossTenantGuard,
                        ApplicationEventPublisher events, UsageLimitService usageLimits) {
        this.repository = repository;
        this.mapper = mapper;
        this.addressMapper = addressMapper;
        this.mediaService = mediaService;
        this.crossTenantGuard = crossTenantGuard;
        this.events = events;
        this.usageLimits = usageLimits;
    }

    @Transactional(readOnly = true)
    public List<StoreResponse> list() {
        return repository.findAllByTenantId(TenantContext.requireTenantId(), Sort.by("name"))
                .stream().map(this::toResponse).toList();
    }

    @Transactional(readOnly = true)
    public StoreResponse get(UUID id) {
        return toResponse(load(id));
    }

    /** Fuso da loja no tenant corrente (datas de validade e alertas de estoque). */
    @Transactional(readOnly = true)
    public ZoneId timezoneOf(UUID storeId) {
        return ZoneId.of(load(storeId).getTimezone());
    }

    @Transactional
    public StoreResponse create(StoreRequest request) {
        Store store = createForTenant(TenantContext.requireTenantId(), request);
        return toResponse(store);
    }

    /**
     * Cria uma loja para o tenant informado. Usado também pelo cadastro de empresas da plataforma,
     * que executa em modo sistema com o tenant recém-criado.
     */
    @Transactional
    public Store createForTenant(UUID tenantId, StoreRequest request) {
        usageLimits.assertCanCreateStore(tenantId);
        String name = request.name().trim();
        if (repository.existsByTenantIdAndNameIgnoreCase(tenantId, name)) {
            throw duplicate("name", "Já existe uma loja com este nome.");
        }
        String slug = resolveSlug(request.slug(), name, null);
        Store store = new Store(tenantId, name, slug, request.type(), timezoneOrDefault(request.timezone()));
        applyDetails(store, request, name, slug);
        Store saved = repository.save(store);
        events.publishEvent(AuditEvent.of(AuditActions.STORE_CREATED)
                .entity(ENTITY, saved.getId())
                .change(null, toResponse(saved))
                .tenant(tenantId)
                .build());
        return saved;
    }

    @Transactional
    public StoreResponse update(UUID id, StoreRequest request) {
        Store store = load(id);
        Versions.ensure(store, request.version());
        StoreResponse before = toResponse(store);
        String name = request.name().trim();
        if (repository.existsByTenantIdAndNameIgnoreCaseAndIdNot(store.getTenantId(), name, id)) {
            throw duplicate("name", "Já existe uma loja com este nome.");
        }
        String slug = resolveSlug(request.slug(), name, store);
        applyDetails(store, request, name, slug);
        Store saved = repository.saveAndFlush(store);
        StoreResponse after = toResponse(saved);
        events.publishEvent(AuditEvent.of(AuditActions.STORE_UPDATED).entity(ENTITY, id).change(before, after).build());
        return after;
    }

    @Transactional
    public StoreResponse activate(UUID id) {
        Store store = load(id);
        if (!store.isActive()) {
            usageLimits.assertCanCreateStore(store.getTenantId());
            store.activate();
            events.publishEvent(AuditEvent.of(AuditActions.STORE_ACTIVATED).entity(ENTITY, id).build());
        }
        return toResponse(repository.saveAndFlush(store));
    }

    @Transactional
    public StoreResponse deactivate(UUID id, String reason) {
        Store store = load(id);
        if (store.isActive()) {
            if (repository.countByTenantIdAndActiveTrue(store.getTenantId()) <= 1) {
                throw new BusinessRuleException("A empresa precisa manter ao menos uma loja ativa.");
            }
            store.deactivate();
            events.publishEvent(AuditEvent.of(AuditActions.STORE_DEACTIVATED).entity(ENTITY, id)
                    .reason(Normalizers.text(reason)).build());
        }
        return toResponse(repository.saveAndFlush(store));
    }

    @Transactional
    public StoreResponse updateLogo(UUID id, byte[] content) {
        Store store = load(id);
        MediaService.StoredMedia previous = currentLogo(store);
        MediaService.StoredMedia stored = mediaService.storeImage(content);
        store.setLogo(stored.id(), stored.format());
        Store saved = repository.saveAndFlush(store);
        if (previous != null) {
            mediaService.deleteAfterCommit(previous.id(), previous.format());
        }
        StoreResponse after = toResponse(saved);
        events.publishEvent(AuditEvent.of(AuditActions.STORE_LOGO_UPDATED).entity(ENTITY, id)
                .change(null, after).build());
        return after;
    }

    @Transactional
    public StoreResponse removeLogo(UUID id) {
        Store store = load(id);
        MediaService.StoredMedia previous = currentLogo(store);
        if (previous == null) {
            return toResponse(store);
        }
        store.clearLogo();
        Store saved = repository.saveAndFlush(store);
        mediaService.deleteAfterCommit(previous.id(), previous.format());
        StoreResponse after = toResponse(saved);
        events.publishEvent(AuditEvent.of(AuditActions.STORE_LOGO_REMOVED).entity(ENTITY, id)
                .change(null, after).build());
        return after;
    }

    @Override
    @Transactional(readOnly = true)
    public boolean isActiveStore(UUID storeId) {
        return repository.existsByIdAndTenantIdAndActiveTrue(storeId, TenantContext.requireTenantId());
    }

    /** Fuso horário da loja do tenant atual (regras de horário, como promoções). */
    @Transactional(readOnly = true)
    public ZoneId zoneOf(UUID storeId) {
        return ZoneId.of(load(storeId).getTimezone());
    }

    /** Lojas ativas do tenant (acesso implícito do proprietário). */
    @Transactional(readOnly = true)
    public List<UUID> activeStoreIds(UUID tenantId) {
        return repository.findActiveIds(tenantId);
    }

    @Transactional(readOnly = true)
    public List<StoreSummary> summaries(UUID tenantId, Collection<UUID> ids) {
        if (ids.isEmpty()) {
            return List.of();
        }
        return repository.findAllByTenantIdAndIdIn(tenantId, ids).stream()
                .map(this::toSummary)
                .sorted((a, b) -> a.name().compareToIgnoreCase(b.name()))
                .toList();
    }

    private StoreSummary toSummary(Store store) {
        StoreSummary summary = mapper.toStoreSummary(store);
        if (store.getLogoMediaId() == null || store.getLogoFormat() == null) {
            return summary;
        }
        ImageFormat format = ImageFormat.fromExtension(store.getLogoFormat()).orElse(null);
        if (format == null) {
            return summary;
        }
        return new StoreSummary(summary.id(), summary.name(), summary.slug(), summary.type(), summary.active(),
                mediaService.url(store.getLogoMediaId(), format, ImageSize.SMALL));
    }

    /** Garante que todas as lojas informadas pertencem ao tenant; tentativas cruzadas são auditadas. */
    @Transactional(readOnly = true)
    public void requireStoresOfTenant(UUID tenantId, Collection<UUID> ids) {
        if (ids.isEmpty()) {
            return;
        }
        Set<UUID> found = repository.findAllByTenantIdAndIdIn(tenantId, ids).stream()
                .map(Store::getId).collect(Collectors.toSet());
        Set<UUID> missing = new HashSet<>(ids);
        missing.removeAll(found);
        if (!missing.isEmpty()) {
            throw crossTenantGuard.notFound(ENTITY, missing.iterator().next(), RESOURCE);
        }
    }

    private StoreResponse toResponse(Store store) {
        StoreResponse response = mapper.toStoreResponse(store);
        if (store.getLogoMediaId() == null || store.getLogoFormat() == null) {
            return response;
        }
        ImageFormat format = ImageFormat.fromExtension(store.getLogoFormat()).orElse(null);
        if (format == null) {
            return response;
        }
        return response.withLogo(
                mediaService.url(store.getLogoMediaId(), format, ImageSize.LARGE),
                mediaService.url(store.getLogoMediaId(), format, ImageSize.SMALL));
    }

    private static MediaService.StoredMedia currentLogo(Store store) {
        if (store.getLogoMediaId() == null || store.getLogoFormat() == null) {
            return null;
        }
        return ImageFormat.fromExtension(store.getLogoFormat())
                .map(format -> new MediaService.StoredMedia(store.getLogoMediaId(), format, 0, 0))
                .orElse(null);
    }

    private Store load(UUID id) {
        UUID tenantId = TenantContext.requireTenantId();
        return repository.findByIdAndTenantId(id, tenantId)
                .orElseThrow(() -> crossTenantGuard.notFound(ENTITY, id, RESOURCE));
    }

    private void applyDetails(Store store, StoreRequest request, String name, String slug) {
        store.updateDetails(name, slug, request.type(),
                CnpjValidator.normalize(Normalizers.text(request.document())),
                Normalizers.email(request.email()),
                Normalizers.phone(request.phone()),
                Normalizers.phone(request.whatsapp()),
                addressMapper.toEntity(request.address()),
                timezoneOrDefault(request.timezone()),
                Normalizers.color(request.primaryColor()));
    }

    private String resolveSlug(String requested, String name, Store existing) {
        UUID ignoreId = existing == null ? null : existing.getId();
        String explicit = Normalizers.text(requested);
        if (explicit != null) {
            if (repository.slugInUse(explicit, ignoreId)) {
                throw duplicate("slug", "Este endereço público já está em uso.");
            }
            return explicit;
        }
        if (existing != null) {
            return existing.getSlug();
        }
        String base = Slugs.from(name);
        String candidate = base;
        for (int attempt = 2; repository.slugInUse(candidate, null); attempt++) {
            if (attempt > MAX_SLUG_ATTEMPTS) {
                throw duplicate("slug", "Não foi possível gerar um endereço público. Informe um manualmente.");
            }
            candidate = Slugs.withSuffix(base, attempt);
        }
        return candidate;
    }

    private static String timezoneOrDefault(String timezone) {
        String value = Normalizers.text(timezone);
        return value == null ? DEFAULT_TIMEZONE : value;
    }

    private static ApiException duplicate(String field, String message) {
        return new ApiException(ErrorCode.DUPLICATE_VALUE, message,
                List.of(new ErrorDetail(field, message, "Unique")));
    }
}
