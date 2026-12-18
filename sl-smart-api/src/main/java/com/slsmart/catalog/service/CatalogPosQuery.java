package com.slsmart.catalog.service;

import com.slsmart.catalog.domain.Addon;
import com.slsmart.catalog.domain.AddonGroup;
import com.slsmart.catalog.domain.ComboItem;
import com.slsmart.catalog.domain.Product;
import com.slsmart.catalog.domain.ProductVariant;
import com.slsmart.catalog.domain.RecipeItem;
import com.slsmart.catalog.dto.AddonGroupResponse;
import com.slsmart.catalog.dto.StockableVariant;
import com.slsmart.catalog.dto.StoreItem;
import com.slsmart.catalog.mapper.CatalogMapper;
import com.slsmart.catalog.repository.AddonGroupRepository;
import com.slsmart.catalog.repository.ProductVariantRepository;
import com.slsmart.catalog.repository.StoreAvailabilityRepository;
import com.slsmart.shared.exception.BusinessRuleException;
import com.slsmart.shared.tenant.CrossTenantGuard;
import com.slsmart.shared.tenant.StoreContext;
import com.slsmart.shared.tenant.TenantContext;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Consultas de catálogo usadas pelo PDV, sem expor repositórios. */
@Service
public class CatalogPosQuery {

    public record StockImpact(UUID variantId, BigDecimal quantity) {
    }

    private static final int MAX_DEPTH = 4;

    public record PricedLine(StoreItem item, ProductVariant variant, List<AddonGroup> groups) {
    }

    private final ProductVariantRepository variants;
    private final StoreAvailabilityRepository availability;
    private final AddonGroupRepository addonGroups;
    private final StorePricingService pricing;
    private final CatalogStockQuery stockQuery;
    private final CatalogMapper mapper;
    private final CrossTenantGuard crossTenantGuard;

    public CatalogPosQuery(ProductVariantRepository variants, StoreAvailabilityRepository availability,
                           AddonGroupRepository addonGroups, StorePricingService pricing,
                           CatalogStockQuery stockQuery, CatalogMapper mapper, CrossTenantGuard crossTenantGuard) {
        this.variants = variants;
        this.availability = availability;
        this.addonGroups = addonGroups;
        this.pricing = pricing;
        this.stockQuery = stockQuery;
        this.mapper = mapper;
        this.crossTenantGuard = crossTenantGuard;
    }

    @Transactional(readOnly = true)
    public PricedLine requireSellable(UUID variantId) {
        UUID tenantId = TenantContext.requireTenantId();
        UUID storeId = StoreContext.requireStoreId();
        ProductVariant variant = variants.findWithProduct(variantId)
                .orElseThrow(() -> crossTenantGuard.notFound(CatalogStockQuery.VARIANT_ENTITY, variantId,
                        CatalogStockQuery.VARIANT_RESOURCE));
        Product product = variant.getProduct();
        if (!variant.isActive() || !product.isActive() || !product.isSellable()) {
            throw new BusinessRuleException("O item \"" + displayName(variant) + "\" não está à venda.");
        }
        boolean unavailable = availability.findAllByTenantIdAndStoreIdAndProductIdIn(tenantId, storeId,
                        List.of(product.getId())).stream()
                .anyMatch(row -> !row.isAvailable());
        if (unavailable) {
            throw new BusinessRuleException("O item \"" + displayName(variant) + "\" não está disponível nesta loja.");
        }
        List<StoreItem> priced = pricing.priceVariants(List.of(variant));
        if (priced.isEmpty()) {
            throw new BusinessRuleException("O item \"" + displayName(variant) + "\" não está à venda.");
        }
        List<UUID> groupIds = product.addonGroupIds();
        List<AddonGroup> groups = groupIds.isEmpty() ? List.of()
                : addonGroups.findAllByTenantIdAndIdIn(tenantId, groupIds).stream()
                        .filter(AddonGroup::isActive).toList();
        return new PricedLine(priced.getFirst(), variant, groups);
    }

    /** Nomes dos ingredientes da ficha técnica, na ordem cadastrada (atalhos "Sem X", D-126). */
    @Transactional(readOnly = true)
    public List<String> ingredientNames(ProductVariant variant) {
        List<UUID> ids = variant.getRecipe().stream().map(RecipeItem::getIngredientVariantId).toList();
        if (ids.isEmpty()) {
            return List.of();
        }
        Map<UUID, String> names = new HashMap<>();
        variants.findRefs(TenantContext.requireTenantId(), ids)
                .forEach(ref -> names.put(ref.variantId(), ref.productName()));
        return ids.stream().map(names::get).filter(java.util.Objects::nonNull).distinct().toList();
    }

    @Transactional(readOnly = true)
    public List<AddonGroupResponse> addonGroupsOf(Product product) {
        List<UUID> ids = product.addonGroupIds();
        if (ids.isEmpty()) {
            return List.of();
        }
        Map<UUID, AddonGroup> byId = new HashMap<>();
        addonGroups.findAllByTenantIdAndIdIn(TenantContext.requireTenantId(), ids)
                .forEach(group -> byId.put(group.getId(), group));
        List<AddonGroupResponse> result = new ArrayList<>();
        for (UUID id : ids) {
            AddonGroup group = byId.get(id);
            if (group != null && group.isActive()) {
                result.add(mapper.toAddonGroupResponse(group, 0).withoutIngredients());
            }
        }
        return result;
    }

    @Transactional(readOnly = true)
    public Addon requireAddon(AddonGroup group, UUID addonId) {
        return group.getOptions().stream()
                .filter(option -> option.getId().equals(addonId) && option.isActive())
                .findFirst()
                .orElseThrow(() -> new BusinessRuleException(
                        "Adicional indisponível no grupo \"" + group.getName() + "\"."));
    }

    @Transactional(readOnly = true)
    public List<StockImpact> stockImpacts(UUID variantId, BigDecimal quantity) {
        return stockImpacts(variantId, quantity, List.of());
    }

    /**
     * Insumos baixados pela venda de {@code quantity} unidades: o próprio item (se controla estoque), a ficha
     * técnica, os componentes do combo e os insumos dos adicionais escolhidos (D-126). O mesmo insumo vindo
     * por caminhos diferentes soma as quantidades.
     */
    @Transactional(readOnly = true)
    public List<StockImpact> stockImpacts(UUID variantId, BigDecimal quantity, Collection<UUID> addonIds) {
        Map<UUID, BigDecimal> totals = new LinkedHashMap<>();
        expand(variantId, quantity, totals, 0);
        if (addonIds != null && !addonIds.isEmpty()) {
            Map<UUID, Long> chosen = new HashMap<>();
            addonIds.forEach(id -> chosen.merge(id, 1L, Long::sum));
            for (Addon addon : addonGroups.findAddons(chosen.keySet())) {
                if (addon.getIngredientVariantId() != null) {
                    BigDecimal times = BigDecimal.valueOf(chosen.get(addon.getId()));
                    expand(addon.getIngredientVariantId(), quantity.multiply(times)
                            .multiply(addon.getIngredientQuantity()).setScale(3, RoundingMode.HALF_UP), totals, 1);
                }
            }
        }
        List<StockableVariant> tracked = stockQuery.findByIds(totals.keySet());
        Set<UUID> trackedIds = new HashSet<>();
        tracked.forEach(item -> {
            if (item.trackStock()) {
                trackedIds.add(item.variantId());
            }
        });
        List<StockImpact> impacts = new ArrayList<>();
        totals.forEach((id, qty) -> {
            if (trackedIds.contains(id) && qty.compareTo(BigDecimal.ZERO) > 0) {
                impacts.add(new StockImpact(id, qty));
            }
        });
        return impacts;
    }

    /** Combo → produto → ficha técnica: o cadastro impede ciclos; o limite de níveis é só uma proteção. */
    private void expand(UUID variantId, BigDecimal quantity, Map<UUID, BigDecimal> totals, int depth) {
        if (depth > MAX_DEPTH) {
            return;
        }
        ProductVariant variant = variants.findWithProduct(variantId).orElse(null);
        if (variant == null) {
            return;
        }
        Product product = variant.getProduct();
        if (product.isTrackStock()) {
            totals.merge(variant.getId(), quantity, BigDecimal::add);
        }
        for (RecipeItem recipe : variant.getRecipe()) {
            expand(recipe.getIngredientVariantId(),
                    quantity.multiply(recipe.getQuantity()).setScale(3, RoundingMode.HALF_UP), totals, depth + 1);
        }
        for (ComboItem combo : product.getComboItems()) {
            expand(combo.getVariantId(),
                    quantity.multiply(combo.getQuantity()).setScale(3, RoundingMode.HALF_UP), totals, depth + 1);
        }
    }

    private static String displayName(ProductVariant variant) {
        String productName = variant.getProduct().getName();
        return variant.getName() == null ? productName : productName + " — " + variant.getName();
    }
}
