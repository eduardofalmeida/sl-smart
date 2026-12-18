package com.slsmart.catalog.service;

import com.slsmart.catalog.domain.Category;
import com.slsmart.catalog.dto.CategoryRequest;
import com.slsmart.catalog.dto.CategoryResponse;
import com.slsmart.catalog.mapper.CatalogMapper;
import com.slsmart.catalog.repository.CategoryRepository;
import com.slsmart.catalog.repository.ProductRepository;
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
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Categorias do catálogo. Regras: dois níveis (subcategorias só sob categorias raiz), nome único entre
 * irmãs, exclusão apenas de categorias vazias (sem subcategorias, produtos ou promoções).
 */
@Service
public class CategoryService {

    static final String ENTITY = "CATEGORY";
    static final String RESOURCE = "Categoria";

    private final CategoryRepository repository;
    private final ProductRepository productRepository;
    private final CatalogMapper mapper;
    private final CrossTenantGuard crossTenantGuard;
    private final ApplicationEventPublisher events;

    public CategoryService(CategoryRepository repository, ProductRepository productRepository, CatalogMapper mapper,
                           CrossTenantGuard crossTenantGuard, ApplicationEventPublisher events) {
        this.repository = repository;
        this.productRepository = productRepository;
        this.mapper = mapper;
        this.crossTenantGuard = crossTenantGuard;
        this.events = events;
    }

    @Transactional(readOnly = true)
    public List<CategoryResponse> list() {
        UUID tenantId = TenantContext.requireTenantId();
        Map<UUID, Long> counts = new HashMap<>();
        for (Object[] row : productRepository.countByCategory(tenantId)) {
            counts.put((UUID) row[0], (Long) row[1]);
        }
        return repository.findAllByTenantId(tenantId, Sort.by("sortOrder", "name")).stream()
                .map(category -> mapper.toCategoryResponse(category, counts.getOrDefault(category.getId(), 0L)))
                .toList();
    }

    @Transactional(readOnly = true)
    public CategoryResponse get(UUID id) {
        return toResponse(load(id));
    }

    @Transactional
    public CategoryResponse create(CategoryRequest request) {
        UUID tenantId = TenantContext.requireTenantId();
        String name = request.name().trim();
        UUID parentId = validateParent(tenantId, request.parentId(), null);
        ensureNameAvailable(tenantId, parentId, name, null);
        Category draft = new Category(tenantId, parentId, name, Normalizers.text(request.description()),
                sortOrder(request));
        draft.assignKitchenStation(CatalogValues.stationCode(request.kitchenStationCode()));
        draft.setServiceFeeExempt(Boolean.TRUE.equals(request.serviceFeeExempt()));
        Category category = repository.saveAndFlush(draft);
        CategoryResponse response = toResponse(category);
        events.publishEvent(AuditEvent.of(AuditActions.CATEGORY_CREATED).entity(ENTITY, category.getId())
                .change(null, response).build());
        return response;
    }

    /**
     * Busca ou cria (importação): categoria raiz e, se informada, subcategoria. Executa na transação de
     * quem chama (sem {@code @Transactional} próprio, para que erros não marquem a transação para rollback).
     */
    public Category findOrCreate(String rootName, String childName) {
        UUID tenantId = TenantContext.requireTenantId();
        Category root = findOrCreateChild(tenantId, null, rootName);
        return childName == null ? root : findOrCreateChild(tenantId, root.getId(), childName);
    }

    @Transactional
    public CategoryResponse update(UUID id, CategoryRequest request) {
        Category category = load(id);
        Versions.ensure(category, request.version());
        UUID tenantId = category.getTenantId();
        String name = request.name().trim();
        UUID parentId = validateParent(tenantId, request.parentId(), category);
        ensureNameAvailable(tenantId, parentId, name, id);
        CategoryResponse before = toResponse(category);
        category.update(parentId, name, Normalizers.text(request.description()), sortOrder(request));
        category.assignKitchenStation(CatalogValues.stationCode(request.kitchenStationCode()));
        category.setServiceFeeExempt(Boolean.TRUE.equals(request.serviceFeeExempt()));
        CategoryResponse after = toResponse(repository.saveAndFlush(category));
        events.publishEvent(AuditEvent.of(AuditActions.CATEGORY_UPDATED).entity(ENTITY, id).change(before, after).build());
        return after;
    }

    @Transactional
    public CategoryResponse activate(UUID id) {
        Category category = load(id);
        if (!category.isActive()) {
            category.activate();
            events.publishEvent(AuditEvent.of(AuditActions.CATEGORY_ACTIVATED).entity(ENTITY, id).build());
        }
        return toResponse(repository.saveAndFlush(category));
    }

    /** Produtos de categorias inativas (ou de subcategorias de raízes inativas) deixam de ser vendidos. */
    @Transactional
    public CategoryResponse deactivate(UUID id, String reason) {
        Category category = load(id);
        if (category.isActive()) {
            category.deactivate();
            events.publishEvent(AuditEvent.of(AuditActions.CATEGORY_DEACTIVATED).entity(ENTITY, id)
                    .reason(Normalizers.text(reason)).build());
        }
        return toResponse(repository.saveAndFlush(category));
    }

    @Transactional
    public void delete(UUID id) {
        Category category = load(id);
        UUID tenantId = category.getTenantId();
        List<String> blockers = new ArrayList<>();
        if (repository.countByTenantIdAndParentId(tenantId, id) > 0) {
            blockers.add("possui subcategorias");
        }
        if (productRepository.countByTenantIdAndCategoryIdIn(tenantId, List.of(id)) > 0) {
            blockers.add("possui produtos");
        }
        if (repository.countPriceRuleTargets(tenantId, id) > 0) {
            blockers.add("é usada em promoções");
        }
        if (!blockers.isEmpty()) {
            throw new BusinessRuleException("A categoria não pode ser excluída porque " + String.join(", ", blockers)
                    + ". Desative-a para ocultá-la.");
        }
        CategoryResponse before = toResponse(category);
        repository.delete(category);
        repository.flush();
        events.publishEvent(AuditEvent.of(AuditActions.CATEGORY_DELETED).entity(ENTITY, id).change(before, null).build());
    }

    /** Categoria do tenant, para validação de outros cadastros (executa na transação de quem chama). */
    public Category require(UUID id, String field) {
        return repository.findByIdAndTenantId(id, TenantContext.requireTenantId())
                .orElseThrow(() -> {
                    crossTenantGuard.notFound(ENTITY, id, RESOURCE);
                    return new ApiException(ErrorCode.VALIDATION_ERROR, "Um ou mais campos estão inválidos.",
                            List.of(new ErrorDetail(field, "Categoria não encontrada.", "NotFound")));
                });
    }

    /** A categoria e, se for raiz, suas subcategorias (executa na transação de quem chama). */
    public List<UUID> withDescendants(UUID categoryId) {
        UUID tenantId = TenantContext.requireTenantId();
        List<UUID> ids = new ArrayList<>();
        ids.add(categoryId);
        repository.findAllByTenantIdAndParentId(tenantId, categoryId).forEach(child -> ids.add(child.getId()));
        return ids;
    }

    // ---- Regras ---------------------------------------------------------------------------------

    private Category load(UUID id) {
        return repository.findByIdAndTenantId(id, TenantContext.requireTenantId())
                .orElseThrow(() -> crossTenantGuard.notFound(ENTITY, id, RESOURCE));
    }

    private UUID validateParent(UUID tenantId, UUID parentId, Category current) {
        if (parentId == null) {
            return null;
        }
        if (current != null && parentId.equals(current.getId())) {
            throw invalidParent("A categoria não pode ser subcategoria de si mesma.");
        }
        Category parent = repository.findByIdAndTenantId(parentId, tenantId)
                .orElseThrow(() -> {
                    crossTenantGuard.notFound(ENTITY, parentId, RESOURCE);
                    return invalidParent("Categoria pai não encontrada.");
                });
        if (!parent.isRoot()) {
            throw invalidParent("Subcategorias só podem ser criadas dentro de uma categoria principal.");
        }
        if (current != null && repository.countByTenantIdAndParentId(tenantId, current.getId()) > 0) {
            throw invalidParent("Uma categoria com subcategorias não pode se tornar subcategoria.");
        }
        return parentId;
    }

    private void ensureNameAvailable(UUID tenantId, UUID parentId, String name, UUID ignoreId) {
        if (repository.nameInUse(tenantId, parentId, name, ignoreId)) {
            throw new ApiException(ErrorCode.DUPLICATE_VALUE, "Já existe uma categoria com este nome neste nível.",
                    List.of(new ErrorDetail("name", "Nome já utilizado.", "Unique")));
        }
    }

    private Category findOrCreateChild(UUID tenantId, UUID parentId, String name) {
        List<Category> siblings = parentId == null
                ? repository.findAllByTenantId(tenantId, Sort.unsorted()).stream().filter(Category::isRoot).toList()
                : repository.findAllByTenantIdAndParentId(tenantId, parentId);
        return siblings.stream().filter(c -> c.getName().equalsIgnoreCase(name)).findFirst()
                .orElseGet(() -> {
                    Category created = repository.saveAndFlush(new Category(tenantId, parentId, name, null, 0));
                    events.publishEvent(AuditEvent.of(AuditActions.CATEGORY_CREATED).entity(ENTITY, created.getId())
                            .change(null, toResponse(created)).build());
                    return created;
                });
    }

    private CategoryResponse toResponse(Category category) {
        long products = productRepository.countByTenantIdAndCategoryIdIn(category.getTenantId(), List.of(category.getId()));
        return mapper.toCategoryResponse(category, products);
    }

    private static int sortOrder(CategoryRequest request) {
        return request.sortOrder() == null ? 0 : request.sortOrder();
    }

    private static ApiException invalidParent(String message) {
        return new ApiException(ErrorCode.VALIDATION_ERROR, "Um ou mais campos estão inválidos.",
                List.of(new ErrorDetail("parentId", message, "InvalidParent")));
    }
}
