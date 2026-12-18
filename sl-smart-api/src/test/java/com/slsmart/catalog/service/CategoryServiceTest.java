package com.slsmart.catalog.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.slsmart.catalog.domain.Category;
import com.slsmart.catalog.dto.CategoryRequest;
import com.slsmart.catalog.dto.CategoryResponse;
import com.slsmart.catalog.mapper.CatalogMapper;
import com.slsmart.catalog.repository.CategoryRepository;
import com.slsmart.catalog.repository.ProductRepository;
import com.slsmart.shared.exception.ApiException;
import com.slsmart.shared.exception.ErrorCode;
import com.slsmart.shared.exception.ResourceNotFoundException;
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
import org.mockito.Mockito;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.test.util.ReflectionTestUtils;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class CategoryServiceTest {

    @Mock
    private CategoryRepository repository;
    @Mock
    private ProductRepository products;
    @Mock
    private CrossTenantGuard crossTenantGuard;
    @Mock
    private ApplicationEventPublisher events;

    private CategoryService service;
    private final UUID tenantId = UUID.randomUUID();

    @BeforeEach
    void setUp() {
        CatalogMapper mapper = Mockito.mock(CatalogMapper.class, Mockito.CALLS_REAL_METHODS);
        service = new CategoryService(repository, products, mapper, crossTenantGuard, events);
        TenantContext.enterTenant(tenantId);
        when(repository.saveAndFlush(any(Category.class))).thenAnswer(invocation -> invocation.getArgument(0));
        when(crossTenantGuard.notFound(any(), any(), any())).thenReturn(new ResourceNotFoundException("Categoria"));
    }

    @AfterEach
    void tearDown() {
        TenantContext.clear();
    }

    @Test
    void createAndUpdateNormalizeTheKitchenStationCode() {
        CategoryResponse created = service.create(new CategoryRequest("Bebidas", null, null, 1, " bar ", true, null));
        assertThat(created.kitchenStationCode()).isEqualTo("BAR");
        assertThat(created.serviceFeeExempt()).isTrue();

        Category stored = stored("Bebidas", null);
        stored.assignKitchenStation("BAR");
        CategoryResponse cleared = service.update(stored.getId(), new CategoryRequest("Bebidas geladas", null, "Frias",
                2, "  ", false, 0L));
        assertThat(cleared.kitchenStationCode()).isNull();
        assertThat(cleared.serviceFeeExempt()).isFalse();
        assertThat(cleared.name()).isEqualTo("Bebidas geladas");
        assertThat(service.get(stored.getId()).description()).isEqualTo("Frias");
    }

    @Test
    void updateRejectsInvalidParents() {
        Category root = stored("Bebidas", null);
        Category child = stored("Cervejas", root.getId());
        Category other = stored("Pratos", null);

        assertThatThrownBy(() -> service.update(root.getId(), new CategoryRequest("Bebidas", root.getId(), null, 0,
                null, false, 0L))).isInstanceOfSatisfying(ApiException.class,
                        error -> assertThat(error.getErrorCode()).isEqualTo(ErrorCode.VALIDATION_ERROR));
        assertThatThrownBy(() -> service.update(other.getId(), new CategoryRequest("Pratos", child.getId(), null, 0,
                null, false, 0L))).isInstanceOf(ApiException.class);
        when(repository.countByTenantIdAndParentId(tenantId, root.getId())).thenReturn(1L);
        assertThatThrownBy(() -> service.update(root.getId(), new CategoryRequest("Bebidas", other.getId(), null, 0,
                null, false, 0L))).isInstanceOf(ApiException.class);
        UUID missing = UUID.randomUUID();
        assertThatThrownBy(() -> service.update(other.getId(), new CategoryRequest("Pratos", missing, null, 0,
                null, false, 0L))).isInstanceOf(ApiException.class);
        verify(crossTenantGuard).notFound(any(), eq(missing), any());
        verify(repository, never()).saveAndFlush(root);
    }

    @Test
    void activateDeactivateAndDescendants() {
        Category root = stored("Bebidas", null);
        Category child = stored("Cervejas", root.getId());
        when(repository.findAllByTenantIdAndParentId(tenantId, root.getId())).thenReturn(List.of(child));

        assertThat(service.deactivate(root.getId(), "fora de linha").active()).isFalse();
        assertThat(service.deactivate(root.getId(), null).active()).isFalse();
        assertThat(service.activate(root.getId()).active()).isTrue();
        assertThat(service.activate(root.getId()).active()).isTrue();
        verify(events, Mockito.times(2)).publishEvent(any(Object.class));
        assertThat(service.withDescendants(root.getId())).containsExactly(root.getId(), child.getId());
        assertThatThrownBy(() -> service.get(UUID.randomUUID())).isInstanceOf(ResourceNotFoundException.class);
    }

    private Category stored(String name, UUID parentId) {
        Category category = new Category(tenantId, parentId, name, null, 0);
        ReflectionTestUtils.setField(category, "version", 0L);
        when(repository.findByIdAndTenantId(category.getId(), tenantId)).thenReturn(Optional.of(category));
        return category;
    }
}
