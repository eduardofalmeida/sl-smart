package com.slsmart.catalog.service;

import com.slsmart.catalog.domain.Category;
import com.slsmart.catalog.domain.PriceRule;
import com.slsmart.catalog.domain.PriceRuleTarget;
import com.slsmart.catalog.domain.Product;
import com.slsmart.catalog.domain.ProductVariant;
import com.slsmart.catalog.domain.StoreAvailability;
import com.slsmart.catalog.domain.StorePrice;
import com.slsmart.catalog.dto.ProductFilter;
import com.slsmart.catalog.dto.StoreItem;
import com.slsmart.catalog.dto.StorePriceRow;
import com.slsmart.catalog.dto.StorePriceUpdateRequest;
import com.slsmart.catalog.repository.CategoryRepository;
import com.slsmart.catalog.repository.PriceRuleRepository;
import com.slsmart.catalog.repository.ProductRepository;
import com.slsmart.catalog.repository.ProductSpecifications;
import com.slsmart.catalog.repository.ProductVariantRepository;
import com.slsmart.catalog.repository.StoreAvailabilityRepository;
import com.slsmart.catalog.repository.StorePriceRepository;
import com.slsmart.catalog.repository.VariantRef;
import com.slsmart.media.domain.ImageSize;
import com.slsmart.media.service.MediaService;
import com.slsmart.shared.audit.AuditActions;
import com.slsmart.shared.audit.AuditEvent;
import com.slsmart.shared.exception.ApiException;
import com.slsmart.shared.exception.ErrorCode;
import com.slsmart.shared.exception.ErrorDetail;
import com.slsmart.shared.security.CurrentPrincipal;
import com.slsmart.shared.tenant.StoreContext;
import com.slsmart.shared.tenant.TenantContext;
import com.slsmart.shared.validation.Gtin;
import com.slsmart.shared.web.PageResponse;
import com.slsmart.shared.web.Pageables;
import com.slsmart.tenant.service.StoreService;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Preços e disponibilidade por loja (loja do cabeçalho X-Store-Id) e consulta de itens vendáveis com o
 * preço vigente: preço da loja (ou base) com a melhor promoção válida no horário local da loja.
 */
@Service
public class StorePricingService {

    static final String STORE_ENTITY = "STORE";
    private static final UUID NO_CATEGORY = new UUID(0L, 0L);

    private final ProductRepository productRepository;
    private final ProductVariantRepository variantRepository;
    private final CategoryRepository categoryRepository;
    private final StorePriceRepository priceRepository;
    private final StoreAvailabilityRepository availabilityRepository;
    private final PriceRuleRepository ruleRepository;
    private final CategoryService categoryService;
    private final StoreService storeService;
    private final MediaService mediaService;
    private final ApplicationEventPublisher events;
    private final Clock clock;

    @SuppressWarnings("java:S107")
    public StorePricingService(ProductRepository productRepository, ProductVariantRepository variantRepository,
                               CategoryRepository categoryRepository, StorePriceRepository priceRepository,
                               StoreAvailabilityRepository availabilityRepository, PriceRuleRepository ruleRepository,
                               CategoryService categoryService, StoreService storeService, MediaService mediaService,
                               ApplicationEventPublisher events, Clock clock) {
        this.productRepository = productRepository;
        this.variantRepository = variantRepository;
        this.categoryRepository = categoryRepository;
        this.priceRepository = priceRepository;
        this.availabilityRepository = availabilityRepository;
        this.ruleRepository = ruleRepository;
        this.categoryService = categoryService;
        this.storeService = storeService;
        this.mediaService = mediaService;
        this.events = events;
        this.clock = clock;
    }

    // ---- Preços e disponibilidade ---------------------------------------------------------------

    @Transactional(readOnly = true)
    public PageResponse<StorePriceRow> list(ProductFilter filter, Pageable pageable) {
        UUID tenantId = TenantContext.requireTenantId();
        UUID storeId = StoreContext.requireStoreId();
        List<UUID> categoryIds = filter.categoryId() == null ? null : categoryService.withDescendants(filter.categoryId());
        Pageable page = Pageables.sanitize(pageable, Map.of("name", "name"), Sort.by("name"));
        Page<Product> products = productRepository.findAll(ProductSpecifications.matching(new ProductSpecifications.Criteria(
                tenantId, filter.search(), categoryIds, filter.type(), true, filter.active(), filter.tag())), page);

        List<UUID> productIds = products.getContent().stream().map(Product::getId).toList();
        List<UUID> variantIds = products.getContent().stream()
                .flatMap(product -> product.getVariants().stream()).map(ProductVariant::getId).toList();
        Map<UUID, BigDecimal> storePrices = variantIds.isEmpty() ? Map.of()
                : priceRepository.findAllByTenantIdAndStoreIdAndVariantIdIn(tenantId, storeId, variantIds).stream()
                        .collect(Collectors.toMap(StorePrice::getVariantId, StorePrice::getSalePrice));
        Set<UUID> unavailable = productIds.isEmpty() ? Set.of()
                : availabilityRepository.findAllByTenantIdAndStoreIdAndProductIdIn(tenantId, storeId, productIds).stream()
                        .filter(a -> !a.isAvailable()).map(StoreAvailability::getProductId).collect(Collectors.toSet());
        Map<UUID, String> categories = categoryNames(tenantId,
                products.getContent().stream().map(Product::getCategoryId).collect(Collectors.toSet()));

        return PageResponse.of(products, product -> new StorePriceRow(product.getId(), product.getName(),
                categories.get(product.getCategoryId()), product.getType(), product.getUnit(), product.isActive(),
                !unavailable.contains(product.getId()),
                product.getVariants().stream().map(variant -> new StorePriceRow.Variant(variant.getId(),
                        variant.getName(), variant.getCode(), variant.isActive(), variant.getSalePrice(),
                        storePrices.get(variant.getId()))).toList()));
    }

    /** Altera preços e disponibilidade em lote; registra uma auditoria com o que efetivamente mudou. */
    @Transactional
    public void update(StorePriceUpdateRequest request) {
        UUID tenantId = TenantContext.requireTenantId();
        UUID storeId = StoreContext.requireStoreId();
        UUID actorId = CurrentPrincipal.require().subjectId();
        Instant now = clock.instant();
        List<StorePriceUpdateRequest.Price> prices = request.prices() == null ? List.of() : request.prices();
        List<StorePriceUpdateRequest.Availability> availability =
                request.availability() == null ? List.of() : request.availability();
        validate(tenantId, prices, availability);

        Map<String, Object> before = new LinkedHashMap<>();
        Map<String, Object> after = new LinkedHashMap<>();
        applyPrices(tenantId, storeId, prices, actorId, now, before, after);
        applyAvailability(tenantId, storeId, availability, actorId, now, before, after);
        if (!after.isEmpty() || !before.isEmpty()) {
            priceRepository.flush();
            events.publishEvent(AuditEvent.of(AuditActions.STORE_PRICES_UPDATED).entity(STORE_ENTITY, storeId)
                    .change(before, after).build());
        }
    }

    // ---- Consulta de itens da loja --------------------------------------------------------------

    /** Precifica variações já carregadas com o produto, no instante atual da loja ativa. */
    @Transactional(readOnly = true)
    public List<StoreItem> priceVariants(List<ProductVariant> variants) {
        UUID tenantId = TenantContext.requireTenantId();
        UUID storeId = StoreContext.requireStoreId();
        LocalDateTime localNow = LocalDateTime.ofInstant(clock.instant(), storeService.zoneOf(storeId));
        return price(tenantId, storeId, variants, localNow);
    }

    /**
     * Itens vendáveis na loja com o preço vigente em {@code at} (padrão: agora). A busca aceita nome,
     * código interno ou código de barras.
     */
    @Transactional(readOnly = true)
    public PageResponse<StoreItem> items(String search, UUID categoryId, Instant at, Pageable pageable) {
        UUID tenantId = TenantContext.requireTenantId();
        UUID storeId = StoreContext.requireStoreId();
        Pageable page = PageRequest.of(Math.max(pageable.getPageNumber(), 0),
                Math.min(Math.max(pageable.getPageSize(), 1), Pageables.MAX_PAGE_SIZE));
        List<UUID> categoryIds = categoryId == null ? List.of(NO_CATEGORY) : categoryService.withDescendants(categoryId);
        String barcode = Gtin.normalize(search);
        Page<ProductVariant> variants = variantRepository.findStoreItems(tenantId, storeId, categoryId == null,
                categoryIds, ProductSpecifications.likePattern(search), barcode, page);
        LocalDateTime localNow = LocalDateTime.ofInstant(at == null ? clock.instant() : at, storeService.zoneOf(storeId));
        return new PageResponse<>(price(tenantId, storeId, variants.getContent(), localNow), variants.getNumber(),
                variants.getSize(), variants.getTotalElements(), variants.getTotalPages());
    }

    private List<StoreItem> price(UUID tenantId, UUID storeId, List<ProductVariant> variants, LocalDateTime localNow) {
        if (variants.isEmpty()) {
            return List.of();
        }
        Map<UUID, BigDecimal> storePrices = priceRepository.findAllByTenantIdAndStoreIdAndVariantIdIn(tenantId, storeId,
                        variants.stream().map(ProductVariant::getId).toList()).stream()
                .collect(Collectors.toMap(StorePrice::getVariantId, StorePrice::getSalePrice));
        Map<UUID, Category> categories = categoryRepository.findAllByTenantIdAndIdIn(tenantId,
                        variants.stream().map(v -> v.getProduct().getCategoryId()).collect(Collectors.toSet())).stream()
                .collect(Collectors.toMap(Category::getId, Function.identity()));
        RuleIndex rules = new RuleIndex(ruleRepository.findActiveForStore(tenantId, storeId));

        List<StoreItem> items = new ArrayList<>(variants.size());
        for (ProductVariant variant : variants) {
            Product product = variant.getProduct();
            Category category = categories.get(product.getCategoryId());
            BigDecimal storePrice = storePrices.getOrDefault(variant.getId(), variant.getSalePrice());
            Optional<PriceCalculator.Applied> applied = PriceCalculator.best(storePrice,
                    rules.candidates(variant, category), localNow);
            String productName = product.getName();
            String displayName = variant.getName() == null ? productName : productName + " — " + variant.getName();
            String thumbnail = product.getImages().isEmpty() ? null : mediaService.url(
                    product.getImages().get(0).getMediaId(), product.getImages().get(0).format(), ImageSize.SMALL);
            items.add(new StoreItem(variant.getId(), product.getId(), productName, variant.getName(), displayName,
                    variant.getCode(), variant.barcodeValues().stream().sorted().toList(), product.getCategoryId(),
                    category == null ? null : category.getName(), product.getType(), product.getUnit(),
                    product.isAgeRestricted(), product.isSendToKitchen(), variant.getSalePrice(), storePrice,
                    applied.map(PriceCalculator.Applied::price).orElse(storePrice),
                    applied.map(a -> new StoreItem.Promotion(a.rule().getId(), a.rule().getName())).orElse(null),
                    thumbnail));
        }
        return items;
    }

    /** Índice das promoções da loja por alvo (variação, produto e categoria). */
    private static final class RuleIndex {
        private final Map<UUID, List<PriceRule>> byVariant = new HashMap<>();
        private final Map<UUID, List<PriceRule>> byProduct = new HashMap<>();
        private final Map<UUID, List<PriceRule>> byCategory = new HashMap<>();

        RuleIndex(Collection<PriceRule> rules) {
            for (PriceRule rule : rules) {
                for (PriceRuleTarget target : rule.getTargets()) {
                    Map<UUID, List<PriceRule>> index = switch (target.kind()) {
                        case VARIANT -> byVariant;
                        case PRODUCT -> byProduct;
                        case CATEGORY -> byCategory;
                    };
                    index.computeIfAbsent(target.targetId(), id -> new ArrayList<>()).add(rule);
                }
            }
        }

        Set<PriceRule> candidates(ProductVariant variant, Category category) {
            Set<PriceRule> result = new HashSet<>();
            result.addAll(byVariant.getOrDefault(variant.getId(), List.of()));
            result.addAll(byProduct.getOrDefault(variant.getProduct().getId(), List.of()));
            result.addAll(byCategory.getOrDefault(variant.getProduct().getCategoryId(), List.of()));
            if (category != null && category.getParentId() != null) {
                result.addAll(byCategory.getOrDefault(category.getParentId(), List.of()));
            }
            return result;
        }
    }

    // ---- Auxiliares -----------------------------------------------------------------------------

    private void validate(UUID tenantId, List<StorePriceUpdateRequest.Price> prices,
                          List<StorePriceUpdateRequest.Availability> availability) {
        List<ErrorDetail> errors = new ArrayList<>();
        Set<UUID> variantIds = new HashSet<>();
        for (int i = 0; i < prices.size(); i++) {
            if (!variantIds.add(prices.get(i).variantId())) {
                errors.add(new ErrorDetail("prices[" + i + "].variantId", "Variação repetida.", "Unique"));
            }
        }
        Set<UUID> productIds = new HashSet<>();
        for (int i = 0; i < availability.size(); i++) {
            if (!productIds.add(availability.get(i).productId())) {
                errors.add(new ErrorDetail("availability[" + i + "].productId", "Produto repetido.", "Unique"));
            }
        }
        Set<UUID> knownVariants = variantIds.isEmpty() ? Set.of()
                : variantRepository.findRefs(tenantId, variantIds).stream().map(VariantRef::variantId)
                        .collect(Collectors.toSet());
        for (int i = 0; i < prices.size(); i++) {
            if (!knownVariants.contains(prices.get(i).variantId())) {
                errors.add(new ErrorDetail("prices[" + i + "].variantId", "Variação não encontrada.", "NotFound"));
            }
        }
        Set<UUID> knownProducts = productIds.isEmpty() ? Set.of()
                : productRepository.findAllByTenantIdAndIdIn(tenantId, productIds).stream().map(Product::getId)
                        .collect(Collectors.toSet());
        for (int i = 0; i < availability.size(); i++) {
            if (!knownProducts.contains(availability.get(i).productId())) {
                errors.add(new ErrorDetail("availability[" + i + "].productId", "Produto não encontrado.", "NotFound"));
            }
        }
        if (!errors.isEmpty()) {
            throw new ApiException(ErrorCode.VALIDATION_ERROR, "Um ou mais campos estão inválidos.", errors);
        }
    }

    @SuppressWarnings("java:S107")
    private void applyPrices(UUID tenantId, UUID storeId, List<StorePriceUpdateRequest.Price> prices, UUID actorId,
                             Instant now, Map<String, Object> before, Map<String, Object> after) {
        if (prices.isEmpty()) {
            return;
        }
        Map<UUID, StorePrice> existing = priceRepository.findAllByTenantIdAndStoreIdAndVariantIdIn(tenantId, storeId,
                        prices.stream().map(StorePriceUpdateRequest.Price::variantId).toList()).stream()
                .collect(Collectors.toMap(StorePrice::getVariantId, Function.identity()));
        for (StorePriceUpdateRequest.Price price : prices) {
            StorePrice current = existing.get(price.variantId());
            BigDecimal old = current == null ? null : current.getSalePrice();
            if (sameAmount(old, price.salePrice())) {
                continue;
            }
            String key = "price:" + price.variantId();
            before.put(key, old);
            after.put(key, price.salePrice());
            if (price.salePrice() == null) {
                priceRepository.delete(current);
            } else {
                StorePrice target = current == null ? new StorePrice(tenantId, storeId, price.variantId()) : current;
                target.change(price.salePrice(), now, actorId);
                priceRepository.save(target);
            }
        }
    }

    @SuppressWarnings("java:S107")
    private void applyAvailability(UUID tenantId, UUID storeId, List<StorePriceUpdateRequest.Availability> availability,
                                   UUID actorId, Instant now, Map<String, Object> before, Map<String, Object> after) {
        if (availability.isEmpty()) {
            return;
        }
        Map<UUID, StoreAvailability> existing = availabilityRepository.findAllByTenantIdAndStoreIdAndProductIdIn(tenantId,
                        storeId, availability.stream().map(StorePriceUpdateRequest.Availability::productId).toList())
                .stream().collect(Collectors.toMap(StoreAvailability::getProductId, Function.identity()));
        for (StorePriceUpdateRequest.Availability item : availability) {
            StoreAvailability current = existing.get(item.productId());
            boolean old = current == null || current.isAvailable();
            if (old == item.available()) {
                continue;
            }
            String key = "available:" + item.productId();
            before.put(key, old);
            after.put(key, item.available());
            if (Boolean.TRUE.equals(item.available())) {
                availabilityRepository.delete(current);
            } else {
                StoreAvailability target = current == null
                        ? new StoreAvailability(tenantId, storeId, item.productId()) : current;
                target.change(false, now, actorId);
                availabilityRepository.save(target);
            }
        }
    }

    private Map<UUID, String> categoryNames(UUID tenantId, Set<UUID> ids) {
        if (ids.isEmpty()) {
            return Map.of();
        }
        return categoryRepository.findAllByTenantIdAndIdIn(tenantId, ids).stream()
                .collect(Collectors.toMap(Category::getId, Category::getName));
    }

    private static boolean sameAmount(BigDecimal a, BigDecimal b) {
        return Objects.equals(a, b) || (a != null && b != null && a.compareTo(b) == 0);
    }
}
