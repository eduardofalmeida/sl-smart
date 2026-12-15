package com.slsmart.catalog.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.when;

import com.slsmart.catalog.domain.MeasureUnit;
import com.slsmart.catalog.dto.StockableVariant;
import com.slsmart.catalog.repository.ProductVariantRepository;
import com.slsmart.shared.exception.BusinessRuleException;
import com.slsmart.shared.exception.ResourceNotFoundException;
import com.slsmart.shared.tenant.CrossTenantGuard;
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
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;

@ExtendWith(MockitoExtension.class)
class CatalogStockQueryTest {

    @Mock
    private ProductVariantRepository variants;
    @Mock
    private CrossTenantGuard crossTenantGuard;

    private CatalogStockQuery query;
    private final UUID tenantId = UUID.randomUUID();
    private final UUID variantId = UUID.randomUUID();

    @BeforeEach
    void setUp() {
        query = new CatalogStockQuery(variants, crossTenantGuard);
        TenantContext.enterTenant(tenantId);
    }

    @AfterEach
    void tearDown() {
        TenantContext.clear();
    }

    @Test
    void requireTrackedRejectsUnknownAndUntracked() {
        when(variants.findStockable(tenantId, variantId)).thenReturn(Optional.empty());
        when(crossTenantGuard.notFound("VARIANT", variantId, "Variação"))
                .thenReturn(new ResourceNotFoundException("Variação"));
        assertThatThrownBy(() -> query.requireTracked(variantId)).isInstanceOf(ResourceNotFoundException.class);

        StockableVariant untracked = new StockableVariant(variantId, UUID.randomUUID(), "Combo", null, null,
                MeasureUnit.UN, false, null, null, true, true);
        when(variants.findStockable(tenantId, variantId)).thenReturn(Optional.of(untracked));
        assertThatThrownBy(() -> query.requireTracked(variantId)).isInstanceOf(BusinessRuleException.class);
    }

    @Test
    void requireTrackedSearchAndFindByIds() {
        StockableVariant tracked = new StockableVariant(variantId, UUID.randomUUID(), "Gin", "1L", "G1",
                MeasureUnit.UN, true, new BigDecimal("2"), new BigDecimal("10"), true, true);
        when(variants.findStockable(tenantId, variantId)).thenReturn(Optional.of(tracked));
        assertThat(query.requireTracked(variantId).displayName()).isEqualTo("Gin — 1L");

        when(variants.findStockableByIds(tenantId, List.of(variantId))).thenReturn(List.of(tracked));
        assertThat(query.findByIds(List.of(variantId))).hasSize(1);
        assertThat(query.findByIds(List.of())).isEmpty();

        when(variants.searchTracked(tenantId, null, PageRequest.of(0, 10)))
                .thenReturn(new PageImpl<>(List.of(tracked)));
        assertThat(query.searchTracked(null, PageRequest.of(0, 10)).getContent()).hasSize(1);
    }
}
