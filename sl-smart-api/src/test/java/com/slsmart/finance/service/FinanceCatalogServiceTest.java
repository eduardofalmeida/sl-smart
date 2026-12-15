package com.slsmart.finance.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

import com.slsmart.finance.domain.CategoryKind;
import com.slsmart.finance.domain.CostCenter;
import com.slsmart.finance.domain.FinancialCategory;
import com.slsmart.finance.dto.NamedCatalogRequest;
import com.slsmart.finance.repository.CostCenterRepository;
import com.slsmart.finance.repository.FinancialCategoryRepository;
import com.slsmart.shared.exception.ApiException;
import com.slsmart.shared.exception.BusinessRuleException;
import com.slsmart.shared.tenant.CrossTenantGuard;
import com.slsmart.shared.tenant.TenantContext;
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
class FinanceCatalogServiceTest {

    @Mock
    private FinancialCategoryRepository categories;
    @Mock
    private CostCenterRepository costCenters;
    @Mock
    private CrossTenantGuard crossTenantGuard;

    private FinanceCatalogService service;
    private final UUID tenantId = UUID.randomUUID();

    @BeforeEach
    void setUp() {
        service = new FinanceCatalogService(categories, costCenters, crossTenantGuard);
        TenantContext.enterTenant(tenantId);
    }

    @AfterEach
    void tearDown() {
        TenantContext.clear();
    }

    @Test
    void createListToggleAndSeed() {
        when(categories.countByTenantId(tenantId)).thenReturn(1L);
        when(costCenters.countByTenantId(tenantId)).thenReturn(1L);
        when(categories.saveAndFlush(any(FinancialCategory.class))).thenAnswer(inv -> inv.getArgument(0));
        when(costCenters.saveAndFlush(any(CostCenter.class))).thenAnswer(inv -> inv.getArgument(0));
        when(categories.findByTenantIdOrderByNameAsc(tenantId)).thenReturn(List.of(
                new FinancialCategory(tenantId, "VENDAS", "Vendas", CategoryKind.INCOME)));
        when(costCenters.findByTenantIdOrderByNameAsc(tenantId)).thenReturn(List.of(
                new CostCenter(tenantId, "OPERACAO", "Operação")));

        var category = service.createCategory(new NamedCatalogRequest("TAXAS2", "Taxas 2", CategoryKind.EXPENSE));
        assertThat(category.code()).isEqualTo("TAXAS2");
        assertThatThrownBy(() -> service.createCategory(new NamedCatalogRequest("X", "X", null)))
                .isInstanceOf(BusinessRuleException.class);
        when(categories.existsByTenantIdAndCodeIgnoreCase(tenantId, "VENDAS")).thenReturn(true);
        assertThatThrownBy(() -> service.createCategory(new NamedCatalogRequest("VENDAS", "Vendas", CategoryKind.INCOME)))
                .isInstanceOf(ApiException.class);

        var center = service.createCostCenter(new NamedCatalogRequest("BAR", "Bar", null));
        assertThat(center.name()).isEqualTo("Bar");
        assertThat(service.listCategories()).hasSize(1);
        assertThat(service.listCostCenters()).hasSize(1);

        FinancialCategory stored = new FinancialCategory(tenantId, "TAXAS2", "Taxas 2", CategoryKind.EXPENSE);
        when(categories.findByIdAndTenantId(stored.getId(), tenantId)).thenReturn(Optional.of(stored));
        assertThat(service.toggleCategory(stored.getId(), false).active()).isFalse();
        assertThat(service.toggleCategory(stored.getId(), true).active()).isTrue();
        assertThat(service.requireCategory(stored.getId()).isActive()).isTrue();

        CostCenter cost = new CostCenter(tenantId, "BAR", "Bar");
        when(costCenters.findByIdAndTenantId(cost.getId(), tenantId)).thenReturn(Optional.of(cost));
        assertThat(service.toggleCostCenter(cost.getId(), false).active()).isFalse();
        assertThatThrownBy(() -> service.requireCostCenter(cost.getId())).isInstanceOf(BusinessRuleException.class);
        assertThat(service.toggleCostCenter(cost.getId(), true).active()).isTrue();
    }
}
