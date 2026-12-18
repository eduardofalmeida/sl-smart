package com.slsmart.catalog.service;

import com.slsmart.catalog.domain.Addon;
import com.slsmart.catalog.domain.AddonGroup;
import com.slsmart.catalog.domain.MeasureUnit;
import com.slsmart.catalog.domain.Product;
import com.slsmart.catalog.domain.ProductDetails;
import com.slsmart.catalog.domain.ProductType;
import com.slsmart.catalog.domain.ProductVariant;
import com.slsmart.catalog.domain.RecipeLine;
import com.slsmart.catalog.dto.StockableVariant;
import com.slsmart.catalog.dto.StoreItem;
import com.slsmart.catalog.mapper.CatalogMapper;
import com.slsmart.catalog.repository.AddonGroupRepository;
import com.slsmart.catalog.repository.ProductVariantRepository;
import com.slsmart.catalog.repository.StoreAvailabilityRepository;
import com.slsmart.catalog.repository.VariantRef;
import com.slsmart.shared.exception.BusinessRuleException;
import com.slsmart.shared.tenant.CrossTenantGuard;
import com.slsmart.shared.tenant.StoreContext;
import com.slsmart.shared.tenant.TenantContext;
import java.math.BigDecimal;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class CatalogPosQueryTest {

    @Mock
    private ProductVariantRepository variants;
    @Mock
    private StoreAvailabilityRepository availability;
    @Mock
    private AddonGroupRepository addonGroups;
    @Mock
    private StorePricingService pricing;
    @Mock
    private CatalogStockQuery stockQuery;
    @Mock
    private CatalogMapper mapper;
    @Mock
    private CrossTenantGuard crossTenantGuard;

    private CatalogPosQuery query;
    private final UUID tenantId = UUID.randomUUID();
    private final UUID storeId = UUID.randomUUID();

    @BeforeEach
    void setUp() {
        query = new CatalogPosQuery(variants, availability, addonGroups, pricing, stockQuery, mapper, crossTenantGuard);
        TenantContext.enterTenant(tenantId);
        StoreContext.set(storeId);
    }

    @AfterEach
    void tearDown() {
        TenantContext.clear();
        StoreContext.clear();
    }

    @Test
    void unknownVariantYieldsNoStockImpact() {
        UUID variantId = UUID.randomUUID();
        when(variants.findWithProduct(variantId)).thenReturn(Optional.empty());
        when(stockQuery.findByIds(any())).thenReturn(List.of());
        assertThat(query.stockImpacts(variantId, BigDecimal.ONE)).isEmpty();
    }

    @Test
    void requireSellablePricesTrackedItemAndAddonRules() {
        Product product = new Product(tenantId, ProductType.STANDARD, new ProductDetails(
                UUID.randomUUID(), "Pilsen", null, MeasureUnit.UN, true, true, null, false, false, null, null, null));
        ProductVariant variant = product.addVariant();
        variant.update(null, "P1", new BigDecimal("8.90"), null, true, 0);
        when(variants.findWithProduct(variant.getId())).thenReturn(Optional.of(variant));
        when(availability.findAllByTenantIdAndStoreIdAndProductIdIn(tenantId, storeId, List.of(product.getId())))
                .thenReturn(List.of());
        StoreItem item = new StoreItem(variant.getId(), product.getId(), "Pilsen", null, "Pilsen", "P1", List.of(),
                product.getCategoryId(), null, ProductType.STANDARD, MeasureUnit.UN, false, false,
                new BigDecimal("8.90"), new BigDecimal("8.90"), new BigDecimal("8.90"), null, null);
        when(pricing.priceVariants(List.of(variant))).thenReturn(List.of(item));
        CatalogPosQuery.PricedLine priced = query.requireSellable(variant.getId());
        assertThat(priced.item().price()).isEqualByComparingTo("8.90");
        assertThat(query.addonGroupsOf(product)).isEmpty();

        AddonGroup group = new AddonGroup(tenantId, "Extras", null, 0, 1);
        assertThatThrownBy(() -> query.requireAddon(group, UUID.randomUUID())).isInstanceOf(BusinessRuleException.class);

        when(stockQuery.findByIds(any())).thenReturn(List.of(new StockableVariant(variant.getId(), product.getId(),
                "Pilsen", null, "P1", MeasureUnit.UN, true, null, null, true, true)));
        assertThat(query.stockImpacts(variant.getId(), BigDecimal.ONE)).hasSize(1);

        product.update(new ProductDetails(product.getCategoryId(), "Pilsen", null, MeasureUnit.UN, false, true, null,
                false, false, null, null, null));
        assertThatThrownBy(() -> query.requireSellable(variant.getId())).isInstanceOf(BusinessRuleException.class);
    }

    private ProductVariant item(String name, MeasureUnit unit, boolean sellable, boolean trackStock) {
        Product product = new Product(tenantId, ProductType.STANDARD, new ProductDetails(
                UUID.randomUUID(), name, null, unit, sellable, trackStock, null, false, false, null, null, null));
        ProductVariant variant = product.addVariant();
        variant.update(null, null, BigDecimal.ONE, null, true, 0);
        return variant;
    }

    private static StockableVariant stockable(ProductVariant variant) {
        return new StockableVariant(variant.getId(), variant.getProduct().getId(), variant.getProduct().getName(),
                null, null, variant.getProduct().getUnit(), true, null, null, true, true);
    }

    @Test
    void recipeAddonsAndSharedIngredientsAreSummed() {
        ProductVariant beef = item("Carne", MeasureUnit.KG, false, true);
        ProductVariant bun = item("Pão", MeasureUnit.UN, false, true);
        ProductVariant bacon = item("Bacon", MeasureUnit.KG, false, true);
        ProductVariant burger = item("X-Burger", MeasureUnit.UN, true, false);
        LinkedHashMap<UUID, RecipeLine> recipe = new LinkedHashMap<>();
        recipe.put(beef.getId(), RecipeLine.of(new BigDecimal("0.150")));
        recipe.put(bun.getId(), RecipeLine.of(BigDecimal.ONE));
        burger.replaceRecipe(recipe);
        // Combo com dois hambúrgueres e mais uma porção de carne: o mesmo insumo chega por dois caminhos.
        Product comboProduct = new Product(tenantId, ProductType.COMBO, new ProductDetails(
                UUID.randomUUID(), "Combo", null, MeasureUnit.UN, true, false, null, false, false, null, null, null));
        ProductVariant combo = comboProduct.addVariant();
        combo.update(null, null, BigDecimal.TEN, null, true, 0);
        LinkedHashMap<UUID, BigDecimal> comboItems = new LinkedHashMap<>();
        comboItems.put(burger.getId(), new BigDecimal("2"));
        comboItems.put(beef.getId(), new BigDecimal("0.100"));
        comboProduct.replaceComboItems(comboItems);
        for (ProductVariant known : List.of(beef, bun, bacon, burger, combo)) {
            when(variants.findWithProduct(known.getId())).thenReturn(Optional.of(known));
        }
        AddonGroup extras = new AddonGroup(tenantId, "Extras", null, 0, 2);
        Addon extraBacon = extras.addOption("Bacon extra", new BigDecimal("4.00"), true, 0);
        extraBacon.useIngredient(bacon.getId(), new BigDecimal("0.030"));
        Addon noStock = extras.addOption("Cebola", BigDecimal.ONE, true, 1);
        when(addonGroups.findAddons(any())).thenReturn(List.of(extraBacon, noStock));
        when(stockQuery.findByIds(any())).thenReturn(List.of(stockable(beef), stockable(bun), stockable(bacon)));

        List<CatalogPosQuery.StockImpact> impacts = query.stockImpacts(combo.getId(), new BigDecimal("2"),
                List.of(extraBacon.getId(), extraBacon.getId(), noStock.getId()));

        Map<UUID, BigDecimal> byId = new HashMap<>();
        impacts.forEach(impact -> byId.put(impact.variantId(), impact.quantity()));
        // 2 combos × (2 × 0,150 + 0,100) = 0,800 kg de carne; 4 pães; 2 combos × 2 baconzinhos × 0,030 = 0,120 kg.
        assertThat(byId.get(beef.getId())).isEqualByComparingTo("0.800");
        assertThat(byId.get(bun.getId())).isEqualByComparingTo("4");
        assertThat(byId.get(bacon.getId())).isEqualByComparingTo("0.120");
        assertThat(byId).hasSize(3);
    }

    @Test
    void ingredientNamesFollowRecipeOrder() {
        ProductVariant onion = item("Cebola", MeasureUnit.KG, false, true);
        ProductVariant cheese = item("Queijo", MeasureUnit.KG, false, true);
        ProductVariant burger = item("X-Burger", MeasureUnit.UN, true, false);
        LinkedHashMap<UUID, RecipeLine> recipe = new LinkedHashMap<>();
        recipe.put(onion.getId(), RecipeLine.of(new BigDecimal("0.020")));
        recipe.put(cheese.getId(), RecipeLine.of(new BigDecimal("0.030")));
        burger.replaceRecipe(recipe);
        when(variants.findRefs(eq(tenantId), any())).thenReturn(List.of(ref(cheese), ref(onion)));

        assertThat(query.ingredientNames(burger)).containsExactly("Cebola", "Queijo");
        assertThat(query.ingredientNames(onion)).isEmpty();
    }

    private static VariantRef ref(ProductVariant variant) {
        return new VariantRef(variant.getId(), variant.getProduct().getId(), variant.getProduct().getName(), null, null,
                variant.getProduct().getUnit(), ProductType.STANDARD, false, true, true, true, BigDecimal.ONE, null);
    }
}
