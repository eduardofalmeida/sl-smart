package com.slsmart.catalog.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

import com.slsmart.catalog.domain.AddonGroup;
import com.slsmart.catalog.domain.MeasureUnit;
import com.slsmart.catalog.domain.Product;
import com.slsmart.catalog.domain.ProductDetails;
import com.slsmart.catalog.domain.ProductType;
import com.slsmart.catalog.domain.ProductVariant;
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
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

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
}
