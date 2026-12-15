package com.slsmart.catalog.service;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.slsmart.catalog.domain.Product;
import com.slsmart.catalog.domain.ProductVariant;
import com.slsmart.catalog.dto.ProductResponse;
import com.slsmart.catalog.mapper.CatalogMapper;
import com.slsmart.catalog.repository.ProductRepository;
import com.slsmart.catalog.repository.ProductVariantRepository;
import com.slsmart.media.service.MediaService;
import com.slsmart.shared.audit.AuditEvent;
import com.slsmart.shared.exception.BusinessRuleException;
import com.slsmart.shared.tenant.CrossTenantGuard;
import com.slsmart.shared.tenant.TenantContext;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;

@ExtendWith(MockitoExtension.class)
class ProductServiceDeleteTest {

    @Mock
    private ProductRepository repository;
    @Mock
    private ProductVariantRepository variantRepository;
    @Mock
    private ProductWriter writer;
    @Mock
    private ProductAssembler assembler;
    @Mock
    private CategoryService categoryService;
    @Mock
    private MediaService mediaService;
    @Mock
    private CatalogMapper mapper;
    @Mock
    private CrossTenantGuard crossTenantGuard;
    @Mock
    private ApplicationEventPublisher events;
    @Mock
    private Product product;
    @Mock
    private ProductVariant variant;
    @Mock
    private ProductResponse snapshot;

    private ProductService service;
    private final UUID tenantId = UUID.randomUUID();
    private final UUID productId = UUID.randomUUID();
    private final UUID variantId = UUID.randomUUID();

    @BeforeEach
    void setUp() {
        service = new ProductService(repository, variantRepository, writer, assembler, categoryService, mediaService,
                mapper, crossTenantGuard, events, Clock.fixed(Instant.parse("2026-11-03T15:00:00Z"), ZoneId.of("UTC")));
        TenantContext.enterTenant(tenantId);
        when(repository.findByIdAndTenantId(productId, tenantId)).thenReturn(Optional.of(product));
        when(product.getTenantId()).thenReturn(tenantId);
        when(product.getId()).thenReturn(productId);
        when(product.getVariants()).thenReturn(List.of(variant));
        when(variant.getId()).thenReturn(variantId);
    }

    @AfterEach
    void tearDown() {
        TenantContext.clear();
    }

    @Test
    void excluiQuandoNadaUsaOProduto() {
        when(variantRepository.combosUsing(tenantId, List.of(variantId))).thenReturn(List.of());
        when(variantRepository.productsUsingAsIngredient(tenantId, List.of(variantId), productId)).thenReturn(List.of());
        when(variantRepository.hasOperationalHistory(tenantId, List.of(variantId))).thenReturn(false);
        when(variantRepository.priceRulesTargetingProduct(tenantId, productId)).thenReturn(List.of());
        when(variantRepository.priceRulesTargeting(tenantId, List.of(variantId))).thenReturn(List.of());
        when(product.getImages()).thenReturn(List.of());
        when(assembler.toResponse(product)).thenReturn(snapshot);

        service.delete(productId);

        verify(variantRepository).deleteFavorites(tenantId, List.of(variantId));
        verify(variantRepository).deleteIdleBalances(tenantId, List.of(variantId));
        verify(repository).delete(product);
        verify(events).publishEvent(any(AuditEvent.class));
    }

    @Test
    void recusaQuandoJaEntrouEmVendaOuEstoque() {
        when(variantRepository.combosUsing(tenantId, List.of(variantId))).thenReturn(List.of());
        when(variantRepository.productsUsingAsIngredient(tenantId, List.of(variantId), productId)).thenReturn(List.of());
        when(variantRepository.hasOperationalHistory(tenantId, List.of(variantId))).thenReturn(true);
        when(variantRepository.priceRulesTargetingProduct(tenantId, productId)).thenReturn(List.of());
        when(variantRepository.priceRulesTargeting(tenantId, List.of(variantId))).thenReturn(List.of());

        assertThatThrownBy(() -> service.delete(productId))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessageContaining("Desative-o");

        verify(repository, never()).delete(product);
    }
}
