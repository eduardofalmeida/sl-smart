package com.slsmart.catalog.service;

import com.slsmart.catalog.domain.Product;
import com.slsmart.catalog.domain.ProductImage;
import com.slsmart.catalog.domain.ProductType;
import com.slsmart.catalog.domain.ProductVariant;
import com.slsmart.catalog.dto.ImageOrderRequest;
import com.slsmart.catalog.dto.ImageResponse;
import com.slsmart.catalog.dto.ProductFilter;
import com.slsmart.catalog.dto.ProductRequest;
import com.slsmart.catalog.dto.ProductResponse;
import com.slsmart.catalog.dto.ProductSummary;
import com.slsmart.catalog.dto.VariantOption;
import com.slsmart.catalog.mapper.CatalogMapper;
import com.slsmart.catalog.repository.ProductRepository;
import com.slsmart.catalog.repository.ProductSpecifications;
import com.slsmart.catalog.repository.ProductVariantRepository;
import com.slsmart.media.service.MediaService;
import com.slsmart.shared.audit.AuditActions;
import com.slsmart.shared.audit.AuditEvent;
import com.slsmart.shared.domain.Versions;
import com.slsmart.shared.exception.ApiException;
import com.slsmart.shared.exception.BusinessRuleException;
import com.slsmart.shared.exception.ErrorCode;
import com.slsmart.shared.exception.ErrorDetail;
import com.slsmart.shared.exception.ResourceNotFoundException;
import com.slsmart.shared.tenant.CrossTenantGuard;
import com.slsmart.shared.tenant.TenantContext;
import com.slsmart.shared.validation.Gtin;
import com.slsmart.shared.validation.Normalizers;
import com.slsmart.shared.web.PageResponse;
import com.slsmart.shared.web.Pageables;
import java.time.Clock;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Cadastro de produtos do catálogo da empresa (regras de validação em {@link ProductWriter}). */
@Service
public class ProductService {

    static final String ENTITY = "PRODUCT";
    static final String RESOURCE = "Produto";
    static final int MAX_IMAGES = 8;
    private static final Map<String, String> SORTS = Map.of(
            "name", "name", "createdAt", "createdAt", "updatedAt", "updatedAt");

    private final ProductRepository repository;
    private final ProductVariantRepository variantRepository;
    private final ProductWriter writer;
    private final ProductAssembler assembler;
    private final CategoryService categoryService;
    private final MediaService mediaService;
    private final CatalogMapper mapper;
    private final CrossTenantGuard crossTenantGuard;
    private final ApplicationEventPublisher events;
    private final Clock clock;

    @SuppressWarnings("java:S107")
    public ProductService(ProductRepository repository, ProductVariantRepository variantRepository,
                          ProductWriter writer, ProductAssembler assembler, CategoryService categoryService,
                          MediaService mediaService, CatalogMapper mapper, CrossTenantGuard crossTenantGuard,
                          ApplicationEventPublisher events, Clock clock) {
        this.repository = repository;
        this.variantRepository = variantRepository;
        this.writer = writer;
        this.assembler = assembler;
        this.categoryService = categoryService;
        this.mediaService = mediaService;
        this.mapper = mapper;
        this.crossTenantGuard = crossTenantGuard;
        this.events = events;
        this.clock = clock;
    }

    @Transactional(readOnly = true)
    public PageResponse<ProductSummary> list(ProductFilter filter, Pageable pageable) {
        UUID tenantId = TenantContext.requireTenantId();
        Pageable page = Pageables.sanitize(pageable, SORTS, Sort.by("name"));
        Page<Product> products = repository.findAll(specification(tenantId, filter), page);
        List<ProductSummary> content = assembler.toSummaries(products.getContent());
        return new PageResponse<>(content, products.getNumber(), products.getSize(), products.getTotalElements(),
                products.getTotalPages());
    }

    @Transactional(readOnly = true)
    public ProductResponse get(UUID id) {
        return assembler.toResponse(load(id));
    }

    @Transactional
    public ProductResponse create(ProductRequest request) {
        Product saved = writer.create(request);
        ProductResponse response = assembler.toResponse(saved);
        events.publishEvent(AuditEvent.of(AuditActions.PRODUCT_CREATED).entity(ENTITY, saved.getId())
                .change(null, response).build());
        return response;
    }

    @Transactional
    public ProductResponse update(UUID id, ProductRequest request) {
        Product product = load(id);
        Versions.ensure(product, request.version());
        ProductResponse before = assembler.toResponse(product);
        ProductResponse after = assembler.toResponse(writer.update(product, request));
        events.publishEvent(AuditEvent.of(AuditActions.PRODUCT_UPDATED).entity(ENTITY, id)
                .change(before, after).build());
        return after;
    }

    @Transactional
    public ProductResponse activate(UUID id) {
        Product product = load(id);
        if (!product.isActive()) {
            if (!categoryService.require(product.getCategoryId(), "categoryId").isActive()) {
                throw new BusinessRuleException("A categoria do produto está inativa. Ative-a ou mude a categoria.");
            }
            product.activate();
            repository.saveAndFlush(product);
            events.publishEvent(AuditEvent.of(AuditActions.PRODUCT_ACTIVATED).entity(ENTITY, id).build());
        }
        return assembler.toResponse(product);
    }

    @Transactional
    public ProductResponse deactivate(UUID id, String reason) {
        Product product = load(id);
        if (product.isActive()) {
            writer.ensureCanDeactivate(product);
            product.deactivate();
            repository.saveAndFlush(product);
            events.publishEvent(AuditEvent.of(AuditActions.PRODUCT_DEACTIVATED).entity(ENTITY, id)
                    .reason(Normalizers.text(reason)).build());
        }
        return assembler.toResponse(product);
    }

    /**
     * Exclusão física só quando nada histórico aponta para o produto. Favorito do PDV e saldo zerado
     * saem junto. Venda, comanda, delivery, estoque, combo, receita ou promoção impedem e pedem desativação.
     */
    @Transactional
    public void delete(UUID id) {
        Product product = load(id);
        ensureCanDelete(product);
        ProductResponse before = assembler.toResponse(product);
        List<ProductImage> images = List.copyOf(product.getImages());
        List<UUID> variantIds = product.getVariants().stream().map(ProductVariant::getId).toList();
        if (!variantIds.isEmpty()) {
            variantRepository.deleteFavorites(product.getTenantId(), variantIds);
            variantRepository.deleteIdleBalances(product.getTenantId(), variantIds);
        }
        repository.delete(product);
        repository.flush();
        images.forEach(image -> mediaService.deleteAfterCommit(image.getMediaId(), image.format()));
        events.publishEvent(AuditEvent.of(AuditActions.PRODUCT_DELETED).entity(ENTITY, id)
                .change(before, null).build());
    }

    private void ensureCanDelete(Product product) {
        UUID tenantId = product.getTenantId();
        List<UUID> variantIds = product.getVariants().stream().map(ProductVariant::getId).toList();
        List<String> reasons = new ArrayList<>();
        if (!variantIds.isEmpty()) {
            List<String> combos = variantRepository.combosUsing(tenantId, variantIds);
            if (!combos.isEmpty()) {
                reasons.add("é componente dos combos " + String.join(", ", combos));
            }
            List<String> recipes = variantRepository.productsUsingAsIngredient(tenantId, variantIds, product.getId());
            if (!recipes.isEmpty()) {
                reasons.add("é ingrediente de " + String.join(", ", recipes));
            }
            if (variantRepository.hasOperationalHistory(tenantId, variantIds)) {
                reasons.add("já entrou em vendas, comandas, delivery ou estoque");
            }
        }
        Set<String> promotions = new LinkedHashSet<>(variantRepository.priceRulesTargetingProduct(tenantId, product.getId()));
        if (!variantIds.isEmpty()) {
            promotions.addAll(variantRepository.priceRulesTargeting(tenantId, variantIds));
        }
        if (!promotions.isEmpty()) {
            reasons.add("está nas promoções " + String.join(", ", promotions));
        }
        if (!reasons.isEmpty()) {
            throw new BusinessRuleException("O produto não pode ser excluído porque "
                    + String.join("; ", reasons) + ". Desative-o para ocultá-lo.");
        }
    }

    // ---- Imagens --------------------------------------------------------------------------------

    @Transactional
    public List<ImageResponse> addImage(UUID id, byte[] content) {
        Product product = load(id);
        if (product.getImages().size() >= MAX_IMAGES) {
            throw new BusinessRuleException("Cada produto pode ter até " + MAX_IMAGES + " imagens.");
        }
        MediaService.StoredMedia media = mediaService.storeImage(content);
        ProductImage image = product.addImage(media.id(), media.format(), media.width(), media.height(),
                clock.instant());
        repository.saveAndFlush(product);
        events.publishEvent(AuditEvent.of(AuditActions.PRODUCT_IMAGE_ADDED).entity(ENTITY, id)
                .change(null, Map.of("imageId", image.getId())).build());
        return assembler.images(product);
    }

    @Transactional
    public List<ImageResponse> removeImage(UUID id, UUID imageId) {
        Product product = load(id);
        ProductImage image = product.findImage(imageId)
                .orElseThrow(() -> new ResourceNotFoundException("Imagem"));
        product.removeImage(image);
        product.reorderImages(product.getImages().stream().map(ProductImage::getId).toList());
        repository.saveAndFlush(product);
        mediaService.deleteAfterCommit(image.getMediaId(), image.format());
        events.publishEvent(AuditEvent.of(AuditActions.PRODUCT_IMAGE_REMOVED).entity(ENTITY, id)
                .change(Map.of("imageId", imageId), null).build());
        return assembler.images(product);
    }

    @Transactional
    public List<ImageResponse> reorderImages(UUID id, ImageOrderRequest request) {
        Product product = load(id);
        List<UUID> current = product.getImages().stream().map(ProductImage::getId).toList();
        if (request.imageIds().size() != current.size() || !new HashSet<>(request.imageIds()).equals(new HashSet<>(current))) {
            throw new ApiException(ErrorCode.VALIDATION_ERROR, "Um ou mais campos estão inválidos.",
                    List.of(new ErrorDetail("imageIds", "Informe todas as imagens do produto, sem repetição.", "Exact")));
        }
        product.reorderImages(request.imageIds());
        repository.saveAndFlush(product);
        return assembler.images(product);
    }

    // ---- Seletor de variações -------------------------------------------------------------------

    @Transactional(readOnly = true)
    public PageResponse<VariantOption> searchVariants(String search, ProductType type, Boolean sellable,
                                                      Boolean trackStock, boolean activeOnly, UUID excludeProductId,
                                                      Pageable pageable) {
        UUID tenantId = TenantContext.requireTenantId();
        Pageable page = PageRequest.of(Math.max(pageable.getPageNumber(), 0),
                Math.min(Math.max(pageable.getPageSize(), 1), Pageables.MAX_PAGE_SIZE));
        String barcode = Gtin.normalize(search);
        if (barcode != null && Gtin.isValid(barcode)) {
            List<UUID> ids = variantRepository.findIdsByBarcode(tenantId, barcode);
            if (!ids.isEmpty()) {
                List<VariantOption> options = variantRepository.findRefs(tenantId, ids).stream()
                        .filter(ref -> type == null || ref.productType() == type)
                        .filter(ref -> sellable == null || ref.sellable() == sellable)
                        .filter(ref -> trackStock == null || ref.trackStock() == trackStock)
                        .filter(ref -> !activeOnly || ref.usable())
                        .filter(ref -> excludeProductId == null || !ref.productId().equals(excludeProductId))
                        .map(mapper::toVariantOption).toList();
                return new PageResponse<>(options, 0, page.getPageSize(), options.size(), options.isEmpty() ? 0 : 1);
            }
        }
        return PageResponse.of(variantRepository.search(tenantId, ProductSpecifications.likePattern(search), type,
                sellable, trackStock, activeOnly, excludeProductId, page), mapper::toVariantOption);
    }

    // ---- Auxiliares -----------------------------------------------------------------------------

    private Product load(UUID id) {
        return repository.findByIdAndTenantId(id, TenantContext.requireTenantId())
                .orElseThrow(() -> crossTenantGuard.notFound(ENTITY, id, RESOURCE));
    }

    private Specification<Product> specification(UUID tenantId, ProductFilter filter) {
        List<UUID> categoryIds = filter.categoryId() == null ? null : categoryService.withDescendants(filter.categoryId());
        return ProductSpecifications.matching(new ProductSpecifications.Criteria(tenantId, filter.search(), categoryIds,
                filter.type(), filter.sellable(), filter.active(), filter.tag()));
    }
}
