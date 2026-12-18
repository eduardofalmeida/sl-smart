package com.slsmart.catalog.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.slsmart.catalog.domain.Category;
import com.slsmart.catalog.domain.MeasureUnit;
import com.slsmart.catalog.domain.Product;
import com.slsmart.catalog.domain.ProductDetails;
import com.slsmart.catalog.domain.ProductType;
import com.slsmart.catalog.repository.CategoryRepository;
import com.slsmart.catalog.repository.ProductRepository;
import com.slsmart.shared.tenant.TenantContext;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class KitchenRoutingQueryTest {

    @Mock
    private ProductRepository products;
    @Mock
    private CategoryRepository categories;

    private KitchenRoutingQuery query;
    private final UUID tenantId = UUID.randomUUID();

    @BeforeEach
    void setUp() {
        query = new KitchenRoutingQuery(products, categories);
        TenantContext.enterTenant(tenantId);
    }

    @AfterEach
    void tearDown() {
        TenantContext.clear();
    }

    @Test
    void productCodeComesFirstThenCategoryThenParentWithoutRepeats() {
        Category drinks = new Category(tenantId, null, "Bebidas", null, 0);
        drinks.assignKitchenStation("BAR");
        Category cocktails = new Category(tenantId, drinks.getId(), "Drinks", null, 0);
        cocktails.assignKitchenStation("DRINKS");
        Category beers = new Category(tenantId, drinks.getId(), "Cervejas", null, 0);
        Category food = new Category(tenantId, null, "Pratos", null, 0);
        Product caipirinha = product(cocktails, null);
        Product pilsen = product(beers, null);
        Product steak = product(food, "GRILL");
        Product plain = product(food, null);
        Product special = product(cocktails, "BAR");
        when(products.findAllByTenantIdAndIdIn(eq(tenantId), any()))
                .thenReturn(List.of(caipirinha, pilsen, steak, plain, special));
        when(categories.findAllByTenantIdAndIdIn(eq(tenantId), any())).thenAnswer(invocation -> {
            java.util.Collection<UUID> ids = invocation.getArgument(1);
            return Arrays.asList(drinks, cocktails, beers, food).stream().filter(c -> ids.contains(c.getId())).toList();
        });

        Map<UUID, List<String>> codes = query.stationPreferences(List.of(caipirinha.getId(), pilsen.getId(),
                steak.getId(), plain.getId(), special.getId()));

        assertThat(codes.get(caipirinha.getId())).containsExactly("DRINKS", "BAR");
        assertThat(codes.get(pilsen.getId())).containsExactly("BAR");
        assertThat(codes.get(steak.getId())).containsExactly("GRILL");
        assertThat(codes.get(plain.getId())).isEmpty();
        assertThat(codes.get(special.getId())).containsExactly("BAR", "DRINKS");
    }

    @Test
    void emptyInputSkipsTheDatabase() {
        assertThat(query.stationPreferences(Arrays.asList((UUID) null))).isEmpty();
        verifyNoInteractions(products, categories);
    }

    @Test
    void normalizesStationCodes() {
        assertThat(CatalogValues.stationCode("  bar ")).isEqualTo("BAR");
        assertThat(CatalogValues.stationCode("  ")).isNull();
        assertThat(CatalogValues.stationCode(null)).isNull();
    }

    private Product product(Category category, String code) {
        return new Product(tenantId, ProductType.STANDARD, new ProductDetails(category.getId(), "P", null,
                MeasureUnit.UN, true, false, null, false, true, null, null, null, code, false));
    }
}
