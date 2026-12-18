package com.slsmart.catalog.service;

import com.slsmart.catalog.domain.Addon;
import com.slsmart.catalog.domain.AddonGroup;
import com.slsmart.catalog.domain.ProductType;
import com.slsmart.catalog.dto.AddonGroupRequest;
import com.slsmart.catalog.dto.AddonGroupResponse;
import com.slsmart.catalog.mapper.CatalogMapper;
import com.slsmart.catalog.repository.AddonGroupRepository;
import com.slsmart.catalog.repository.ProductVariantRepository;
import com.slsmart.catalog.repository.VariantRef;
import com.slsmart.shared.audit.AuditActions;
import com.slsmart.shared.audit.AuditEvent;
import com.slsmart.shared.domain.Versions;
import com.slsmart.shared.exception.ApiException;
import com.slsmart.shared.exception.BusinessRuleException;
import com.slsmart.shared.exception.ErrorCode;
import com.slsmart.shared.exception.ErrorDetail;
import com.slsmart.shared.tenant.CrossTenantGuard;
import com.slsmart.shared.tenant.TenantContext;
import com.slsmart.shared.validation.Normalizers;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Grupos de adicionais. Regras: nome único na empresa; opções com nomes distintos; mínimo ≤ máximo e
 * máximo ≤ quantidade de opções ativas; exclusão apenas de grupos não usados em produtos.
 */
@Service
public class AddonGroupService {

    static final String ENTITY = "ADDON_GROUP";
    static final String RESOURCE = "Grupo de adicionais";

    private final AddonGroupRepository repository;
    private final CatalogMapper mapper;
    private final CrossTenantGuard crossTenantGuard;
    private final ApplicationEventPublisher events;
    private final ProductVariantRepository variants;

    public AddonGroupService(AddonGroupRepository repository, CatalogMapper mapper, CrossTenantGuard crossTenantGuard,
                             ApplicationEventPublisher events, ProductVariantRepository variants) {
        this.repository = repository;
        this.variants = variants;
        this.mapper = mapper;
        this.crossTenantGuard = crossTenantGuard;
        this.events = events;
    }

    @Transactional(readOnly = true)
    public List<AddonGroupResponse> list() {
        UUID tenantId = TenantContext.requireTenantId();
        Map<UUID, Long> counts = new HashMap<>();
        for (Object[] row : repository.countProductsByGroup(tenantId)) {
            counts.put((UUID) row[0], (Long) row[1]);
        }
        List<AddonGroupResponse> groups = repository.findAllByTenantId(tenantId, Sort.by("name")).stream()
                .map(group -> mapper.toAddonGroupResponse(group, counts.getOrDefault(group.getId(), 0L)))
                .toList();
        Map<UUID, String> names = ingredientNames(groups);
        return groups.stream().map(group -> group.withIngredientNames(names)).toList();
    }

    @Transactional(readOnly = true)
    public AddonGroupResponse get(UUID id) {
        return toResponse(load(id));
    }

    @Transactional
    public AddonGroupResponse create(AddonGroupRequest request) {
        UUID tenantId = TenantContext.requireTenantId();
        String name = request.name().trim();
        validate(request, null);
        validateIngredients(request);
        ensureNameAvailable(tenantId, name, null);
        AddonGroup group = new AddonGroup(tenantId, name, Normalizers.text(request.description()),
                request.minSelect(), request.maxSelect());
        syncOptions(group, request.options());
        AddonGroup saved = repository.saveAndFlush(group);
        AddonGroupResponse response = toResponse(saved);
        events.publishEvent(AuditEvent.of(AuditActions.ADDON_GROUP_CREATED).entity(ENTITY, saved.getId())
                .change(null, response).build());
        return response;
    }

    @Transactional
    public AddonGroupResponse update(UUID id, AddonGroupRequest request) {
        AddonGroup group = load(id);
        Versions.ensure(group, request.version());
        String name = request.name().trim();
        validate(request, group);
        validateIngredients(request);
        ensureNameAvailable(group.getTenantId(), name, id);
        AddonGroupResponse before = toResponse(group);
        group.update(name, Normalizers.text(request.description()), request.minSelect(), request.maxSelect());
        syncOptions(group, request.options());
        AddonGroupResponse after = toResponse(repository.saveAndFlush(group));
        events.publishEvent(AuditEvent.of(AuditActions.ADDON_GROUP_UPDATED).entity(ENTITY, id)
                .change(before, after).build());
        return after;
    }

    @Transactional
    public AddonGroupResponse activate(UUID id) {
        AddonGroup group = load(id);
        if (!group.isActive()) {
            group.activate();
            events.publishEvent(AuditEvent.of(AuditActions.ADDON_GROUP_ACTIVATED).entity(ENTITY, id).build());
        }
        return toResponse(repository.saveAndFlush(group));
    }

    @Transactional
    public AddonGroupResponse deactivate(UUID id, String reason) {
        AddonGroup group = load(id);
        if (group.isActive()) {
            group.deactivate();
            events.publishEvent(AuditEvent.of(AuditActions.ADDON_GROUP_DEACTIVATED).entity(ENTITY, id)
                    .reason(Normalizers.text(reason)).build());
        }
        return toResponse(repository.saveAndFlush(group));
    }

    @Transactional
    public void delete(UUID id) {
        AddonGroup group = load(id);
        long products = repository.countProducts(group.getTenantId(), id);
        if (products > 0) {
            throw new BusinessRuleException("O grupo é usado em " + products
                    + " produto(s). Remova-o dos produtos ou desative-o.");
        }
        AddonGroupResponse before = toResponse(group);
        repository.delete(group);
        repository.flush();
        events.publishEvent(AuditEvent.of(AuditActions.ADDON_GROUP_DELETED).entity(ENTITY, id).change(before, null).build());
    }

    /**
     * Grupos do tenant informados em um produto (executa na transação de quem chama). Grupos inexistentes
     * geram erro de validação; tentativas de outro tenant são auditadas.
     */
    public Map<UUID, AddonGroup> requireAll(List<UUID> ids, String field) {
        if (ids.isEmpty()) {
            return Map.of();
        }
        Map<UUID, AddonGroup> found = repository.findAllByTenantIdAndIdIn(TenantContext.requireTenantId(), ids).stream()
                .collect(Collectors.toMap(AddonGroup::getId, Function.identity()));
        for (UUID id : ids) {
            if (!found.containsKey(id)) {
                crossTenantGuard.notFound(ENTITY, id, RESOURCE);
                throw new ApiException(ErrorCode.VALIDATION_ERROR, "Um ou mais campos estão inválidos.",
                        List.of(new ErrorDetail(field, "Grupo de adicionais não encontrado.", "NotFound")));
            }
        }
        return found;
    }

    // ---- Regras ---------------------------------------------------------------------------------

    private AddonGroup load(UUID id) {
        return repository.findByIdAndTenantId(id, TenantContext.requireTenantId())
                .orElseThrow(() -> crossTenantGuard.notFound(ENTITY, id, RESOURCE));
    }

    /** Insumo do adicional (D-126): variação existente de produto simples, com quantidade informada. */
    private void validateIngredients(AddonGroupRequest request) {
        List<ErrorDetail> errors = new ArrayList<>();
        Set<UUID> ids = request.options().stream().map(AddonGroupRequest.Option::ingredientVariantId)
                .filter(Objects::nonNull).collect(Collectors.toSet());
        Map<UUID, VariantRef> refs = ids.isEmpty() ? Map.of()
                : variants.findRefs(TenantContext.requireTenantId(), ids).stream()
                        .collect(Collectors.toMap(VariantRef::variantId, Function.identity()));
        for (int i = 0; i < request.options().size(); i++) {
            AddonGroupRequest.Option option = request.options().get(i);
            if ((option.ingredientVariantId() == null) != (option.ingredientQuantity() == null)) {
                errors.add(new ErrorDetail("options[" + i + "].ingredientQuantity",
                        "Informe o insumo e a quantidade baixada.", "Ingredient"));
                continue;
            }
            if (option.ingredientVariantId() == null) {
                continue;
            }
            VariantRef ref = refs.get(option.ingredientVariantId());
            if (ref == null) {
                errors.add(new ErrorDetail("options[" + i + "].ingredientVariantId", "Insumo não encontrado.",
                        "NotFound"));
            } else if (ref.productType() != ProductType.STANDARD) {
                errors.add(new ErrorDetail("options[" + i + "].ingredientVariantId",
                        "Combos não podem ser insumo de adicional.", "Combo"));
            }
        }
        if (!errors.isEmpty()) {
            throw new ApiException(ErrorCode.VALIDATION_ERROR, "Um ou mais campos estão inválidos.", errors);
        }
    }

    private static void validate(AddonGroupRequest request, AddonGroup existing) {
        List<ErrorDetail> errors = new ArrayList<>();
        if (request.minSelect() > request.maxSelect()) {
            errors.add(new ErrorDetail("minSelect", "O mínimo não pode ser maior que o máximo.", "Range"));
        }
        Set<String> names = new HashSet<>();
        Set<UUID> knownIds = existing == null ? Set.of()
                : existing.getOptions().stream().map(Addon::getId).collect(Collectors.toSet());
        long activeOptions = 0;
        for (int i = 0; i < request.options().size(); i++) {
            AddonGroupRequest.Option option = request.options().get(i);
            if (!names.add(option.name().trim().toLowerCase(Locale.ROOT))) {
                errors.add(new ErrorDetail("options[" + i + "].name", "Opção repetida.", "Unique"));
            }
            if (option.id() != null && !knownIds.contains(option.id())) {
                errors.add(new ErrorDetail("options[" + i + "].id", "Opção não pertence a este grupo.", "NotFound"));
            }
            if (!Boolean.FALSE.equals(option.active())) {
                activeOptions++;
            }
        }
        if (request.maxSelect() > activeOptions) {
            errors.add(new ErrorDetail("maxSelect", "O máximo não pode superar a quantidade de opções ativas.", "Range"));
        }
        if (!errors.isEmpty()) {
            throw new ApiException(ErrorCode.VALIDATION_ERROR, "Um ou mais campos estão inválidos.", errors);
        }
    }

    private void ensureNameAvailable(UUID tenantId, String name, UUID ignoreId) {
        if (repository.nameInUse(tenantId, name, ignoreId)) {
            throw new ApiException(ErrorCode.DUPLICATE_VALUE, "Já existe um grupo de adicionais com este nome.",
                    List.of(new ErrorDetail("name", "Nome já utilizado.", "Unique")));
        }
    }

    private static void syncOptions(AddonGroup group, List<AddonGroupRequest.Option> options) {
        Set<UUID> keep = options.stream().map(AddonGroupRequest.Option::id).filter(Objects::nonNull)
                .collect(Collectors.toSet());
        group.getOptions().removeIf(option -> !keep.contains(option.getId()));
        Map<UUID, Addon> existing = group.getOptions().stream().collect(Collectors.toMap(Addon::getId, a -> a));
        for (int i = 0; i < options.size(); i++) {
            AddonGroupRequest.Option option = options.get(i);
            boolean active = !Boolean.FALSE.equals(option.active());
            if (option.id() == null) {
                group.addOption(option.name().trim(), option.price(), active, i)
                        .useIngredient(option.ingredientVariantId(), option.ingredientQuantity());
            } else {
                Addon current = existing.get(option.id());
                current.update(option.name().trim(), option.price(), active, i);
                current.useIngredient(option.ingredientVariantId(), option.ingredientQuantity());
            }
        }
        group.getOptions().sort((a, b) -> Integer.compare(a.getSortOrder(), b.getSortOrder()));
    }

    private AddonGroupResponse toResponse(AddonGroup group) {
        AddonGroupResponse response = mapper.toAddonGroupResponse(group,
                repository.countProducts(group.getTenantId(), group.getId()));
        return response.withIngredientNames(ingredientNames(List.of(response)));
    }

    private Map<UUID, String> ingredientNames(List<AddonGroupResponse> groups) {
        Set<UUID> ids = groups.stream().flatMap(group -> group.options().stream())
                .map(AddonGroupResponse.Option::ingredientVariantId).filter(Objects::nonNull)
                .collect(Collectors.toSet());
        if (ids.isEmpty()) {
            return Map.of();
        }
        return variants.findRefs(TenantContext.requireTenantId(), ids).stream()
                .collect(Collectors.toMap(VariantRef::variantId, VariantRef::displayName));
    }
}
