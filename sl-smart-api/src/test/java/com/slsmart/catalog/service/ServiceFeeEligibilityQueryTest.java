package com.slsmart.catalog.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;

import com.slsmart.catalog.domain.Category;
import com.slsmart.catalog.domain.MeasureUnit;
import com.slsmart.catalog.domain.Product;
import com.slsmart.catalog.domain.ProductDetails;
import com.slsmart.catalog.domain.ProductType;
import com.slsmart.catalog.repository.CategoryRepository;
import com.slsmart.catalog.repository.ProductRepository;
import com.slsmart.shared.tenant.TenantContext;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class ServiceFeeEligibilityQueryTest {

    @Mock
    private ProductRepository products;
    @Mock
    private CategoryRepository categories;

    private ServiceFeeEligibilityQuery query;
    private final UUID tenantId = UUID.randomUUID();

    @BeforeEach
    void setUp() {
        query = new ServiceFeeEligibilityQuery(products, categories);
        TenantContext.enterTenant(tenantId);
    }

    @AfterEach
    void tearDown() {
        TenantContext.clear();
    }

    @Test
    void productCategoryOrParentMakesTheItemExempt() {
        Category drinks = category(null, false);
        Category beers = category(drinks.getId(), false);
        Category couvert = category(null, true);
        Category exemptRoot = category(null, true);
        Category underExempt = category(exemptRoot.getId(), false);

        assertThat(query.exempt(product(beers, false).getId())).isFalse();
        assertThat(query.exempt(product(beers, true).getId())).isTrue();
        assertThat(query.exempt(product(couvert, false).getId())).isTrue();
        assertThat(query.exempt(product(underExempt, false).getId())).isTrue();
        assertThat(query.exempt(product(drinks, false).getId())).isFalse();
    }

    @Test
    void unknownProductOrMissingCategoryPays() {
        assertThat(query.exempt(null)).isFalse();
        assertThat(query.exempt(UUID.randomUUID())).isFalse();
        Category ghost = new Category(tenantId, null, "Sumiu", null, 0);
        assertThat(query.exempt(product(ghost, false).getId())).isFalse();
    }

    private Category category(UUID parentId, boolean exempt) {
        Category category = new Category(tenantId, parentId, "C" + UUID.randomUUID(), null, 0);
        category.setServiceFeeExempt(exempt);
        when(categories.findByIdAndTenantId(category.getId(), tenantId)).thenReturn(Optional.of(category));
        return category;
    }

    private Product product(Category category, boolean exempt) {
        Product product = new Product(tenantId, ProductType.STANDARD, new ProductDetails(category.getId(), "P", null,
                MeasureUnit.UN, true, false, null, false, true, null, null, null, null, exempt));
        when(products.findByIdAndTenantId(product.getId(), tenantId)).thenReturn(Optional.of(product));
        return product;
    }
}
