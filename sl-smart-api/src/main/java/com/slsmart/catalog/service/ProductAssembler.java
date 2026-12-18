package com.slsmart.catalog.service;

import com.slsmart.catalog.domain.AddonGroup;
import com.slsmart.catalog.domain.Category;
import com.slsmart.catalog.domain.ComboItem;
import com.slsmart.catalog.domain.Product;
import com.slsmart.catalog.domain.ProductImage;
import com.slsmart.catalog.domain.ProductVariant;
import com.slsmart.catalog.domain.RecipeItem;
import com.slsmart.catalog.dto.ImageResponse;
import com.slsmart.catalog.dto.ProductResponse;
import com.slsmart.catalog.dto.ProductSummary;
import com.slsmart.catalog.repository.AddonGroupRepository;
import com.slsmart.catalog.repository.CategoryRepository;
import com.slsmart.catalog.repository.ProductVariantRepository;
import com.slsmart.catalog.repository.VariantRef;
import com.slsmart.media.domain.ImageSize;
import com.slsmart.media.service.MediaService;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.stereotype.Component;

/** Monta as respostas de produto: nomes de referências, custos calculados, margem e URLs das imagens. */
@Component
public class ProductAssembler {

    private static final BigDecimal HUNDRED = BigDecimal.valueOf(100);

    private final CategoryRepository categoryRepository;
    private final AddonGroupRepository addonGroupRepository;
    private final ProductVariantRepository variantRepository;
    private final MediaService mediaService;

    public ProductAssembler(CategoryRepository categoryRepository, AddonGroupRepository addonGroupRepository,
                            ProductVariantRepository variantRepository, MediaService mediaService) {
        this.categoryRepository = categoryRepository;
        this.addonGroupRepository = addonGroupRepository;
        this.variantRepository = variantRepository;
        this.mediaService = mediaService;
    }

    public ProductResponse toResponse(Product product) {
        UUID tenantId = product.getTenantId();
        String categoryName = categoryRepository.findByIdAndTenantId(product.getCategoryId(), tenantId)
                .map(Category::getName).orElse(null);
        Set<UUID> referenced = new HashSet<>();
        product.getVariants().forEach(v -> v.getRecipe().forEach(r -> referenced.add(r.getIngredientVariantId())));
        product.getComboItems().forEach(c -> referenced.add(c.getVariantId()));
        Map<UUID, VariantRef> refs = referenced.isEmpty() ? Map.of()
                : variantRepository.findRefs(tenantId, referenced).stream()
                        .collect(Collectors.toMap(VariantRef::variantId, Function.identity()));

        List<ProductResponse.ComboItem> comboItems = product.getComboItems().stream()
                .map(item -> toComboItem(item, refs.get(item.getVariantId()))).toList();
        BigDecimal comboCost = product.isCombo() ? comboCost(product.getComboItems(), refs) : null;
        List<ProductResponse.Variant> variants = product.getVariants().stream()
                .map(variant -> toVariant(variant, refs, comboCost)).toList();

        return new ProductResponse(product.getId(), product.getCategoryId(), categoryName, product.getName(),
                product.getDescription(), product.getType(), product.getUnit(), product.isSellable(),
                product.isTrackStock(), product.getMinStock(), product.isAgeRestricted(), product.isSendToKitchen(),
                product.getKitchenStationCode(), product.isServiceFeeExempt(),
                product.getNcm(), product.getCest(), product.getCfop(), sortedTags(product), product.isActive(),
                variants, comboItems, addonGroups(product), images(product), product.getCreatedAt(),
                product.getUpdatedAt(), product.getVersion());
    }

    public List<ProductSummary> toSummaries(Collection<Product> products) {
        if (products.isEmpty()) {
            return List.of();
        }
        UUID tenantId = products.iterator().next().getTenantId();
        Set<UUID> categoryIds = products.stream().map(Product::getCategoryId).collect(Collectors.toSet());
        Map<UUID, String> categories = categoryRepository.findAllByTenantIdAndIdIn(tenantId, categoryIds).stream()
                .collect(Collectors.toMap(Category::getId, Category::getName));
        return products.stream().map(product -> toSummary(product, categories)).toList();
    }

    public List<ImageResponse> images(Product product) {
        return product.getImages().stream().map(this::toImage).toList();
    }

    // ---- Auxiliares -----------------------------------------------------------------------------

    private ProductSummary toSummary(Product product, Map<UUID, String> categories) {
        List<ProductVariant> active = product.getVariants().stream().filter(ProductVariant::isActive).toList();
        BigDecimal min = active.stream().map(ProductVariant::getSalePrice).min(Comparator.naturalOrder()).orElse(null);
        BigDecimal max = active.stream().map(ProductVariant::getSalePrice).max(Comparator.naturalOrder()).orElse(null);
        List<String> codes = product.getVariants().stream().map(ProductVariant::getCode).filter(Objects::nonNull).toList();
        String thumbnail = product.getImages().isEmpty() ? null : mediaService.url(product.getImages().get(0).getMediaId(),
                product.getImages().get(0).format(), ImageSize.SMALL);
        return new ProductSummary(product.getId(), product.getName(), product.getCategoryId(),
                categories.get(product.getCategoryId()), product.getType(), product.getUnit(), product.isSellable(),
                product.isActive(), product.getVariants().size(), min, max, codes, sortedTags(product), thumbnail,
                product.getVariants().stream().anyMatch(ProductVariant::hasRecipe), product.getVersion());
    }

    private ProductResponse.Variant toVariant(ProductVariant variant, Map<UUID, VariantRef> refs, BigDecimal comboCost) {
        List<ProductResponse.RecipeItem> recipe = new ArrayList<>();
        BigDecimal recipeCost = variant.hasRecipe() ? BigDecimal.ZERO : comboCost;
        for (RecipeItem item : variant.getRecipe()) {
            VariantRef ref = refs.get(item.getIngredientVariantId());
            BigDecimal unitCost = ref == null ? null : ref.costPrice();
            BigDecimal total = unitCost == null ? null : scale(unitCost.multiply(item.getQuantity()));
            recipeCost = recipeCost == null || total == null ? null : recipeCost.add(total);
            recipe.add(new ProductResponse.RecipeItem(item.getIngredientVariantId(),
                    ref == null ? null : ref.displayName(), ref == null ? null : ref.unit(), item.getQuantity(),
                    unitCost, total, item.getInputUnit(), item.getInputQuantity()));
        }
        BigDecimal cost = variant.getCostPrice() != null ? variant.getCostPrice() : recipeCost;
        return new ProductResponse.Variant(variant.getId(), variant.getName(), variant.getCode(), variant.getSalePrice(),
                variant.getCostPrice(), recipeCost, margin(variant.getSalePrice(), cost), variant.isActive(),
                variant.barcodeValues().stream().sorted().toList(), recipe, variant.getPurchaseUnit(),
                variant.getPurchaseFactor());
    }

    private static BigDecimal comboCost(List<ComboItem> items, Map<UUID, VariantRef> refs) {
        BigDecimal total = BigDecimal.ZERO;
        for (ComboItem item : items) {
            VariantRef ref = refs.get(item.getVariantId());
            if (ref == null || ref.costPrice() == null) {
                return null;
            }
            total = total.add(ref.costPrice().multiply(item.getQuantity()));
        }
        return scale(total);
    }

    private static ProductResponse.ComboItem toComboItem(ComboItem item, VariantRef ref) {
        return new ProductResponse.ComboItem(item.getVariantId(), ref == null ? null : ref.displayName(),
                ref == null ? null : ref.unit(), item.getQuantity(), ref == null ? null : ref.salePrice());
    }

    private List<ProductResponse.AddonGroupRef> addonGroups(Product product) {
        List<UUID> ids = product.addonGroupIds();
        if (ids.isEmpty()) {
            return List.of();
        }
        Map<UUID, AddonGroup> groups = addonGroupRepository.findAllByTenantIdAndIdIn(product.getTenantId(), ids).stream()
                .collect(Collectors.toMap(AddonGroup::getId, Function.identity()));
        return ids.stream().map(groups::get).filter(Objects::nonNull)
                .map(group -> new ProductResponse.AddonGroupRef(group.getId(), group.getName(), group.isActive()))
                .toList();
    }

    private ImageResponse toImage(ProductImage image) {
        return new ImageResponse(image.getId(), mediaService.url(image.getMediaId(), image.format(), ImageSize.LARGE),
                mediaService.url(image.getMediaId(), image.format(), ImageSize.SMALL), image.getWidth(),
                image.getHeight());
    }

    private static List<String> sortedTags(Product product) {
        return product.tagValues().stream().sorted().toList();
    }

    /** Margem sobre o preço de venda, em %; nula sem custo ou com preço zero. */
    static BigDecimal margin(BigDecimal salePrice, BigDecimal cost) {
        if (cost == null || salePrice == null || salePrice.signum() == 0) {
            return null;
        }
        return salePrice.subtract(cost).multiply(HUNDRED).divide(salePrice, 2, RoundingMode.HALF_UP);
    }

    private static BigDecimal scale(BigDecimal value) {
        return value.setScale(4, RoundingMode.HALF_UP);
    }
}
