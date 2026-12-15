package com.slsmart.inventory.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

import com.slsmart.catalog.domain.MeasureUnit;
import com.slsmart.catalog.dto.StockableVariant;
import com.slsmart.catalog.service.CatalogStockQuery;
import com.slsmart.inventory.domain.CountStatus;
import com.slsmart.inventory.domain.StockBalance;
import com.slsmart.inventory.domain.StockCount;
import com.slsmart.inventory.dto.CountRequest;
import com.slsmart.inventory.repository.StockBalanceRepository;
import com.slsmart.inventory.repository.StockCountRepository;
import com.slsmart.shared.exception.BusinessRuleException;
import com.slsmart.shared.exception.ResourceNotFoundException;
import com.slsmart.shared.tenant.CrossTenantGuard;
import com.slsmart.shared.tenant.StoreContext;
import com.slsmart.shared.tenant.TenantContext;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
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
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.test.util.ReflectionTestUtils;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class StockCountServiceTest {

    @Mock
    private StockCountRepository repository;
    @Mock
    private StockBalanceRepository balances;
    @Mock
    private StockLedger ledger;
    @Mock
    private StockQueryService queries;
    @Mock
    private CatalogStockQuery catalog;
    @Mock
    private CrossTenantGuard crossTenantGuard;
    @Mock
    private ApplicationEventPublisher events;

    private StockCountService service;
    private final UUID tenantId = UUID.randomUUID();
    private final UUID storeId = UUID.randomUUID();
    private final UUID variantId = UUID.randomUUID();

    @BeforeEach
    void setUp() {
        service = new StockCountService(repository, balances, ledger, queries, catalog, crossTenantGuard, events,
                Clock.fixed(Instant.parse("2026-10-30T15:00:00Z"), ZoneOffset.UTC));
        TenantContext.enterTenant(tenantId);
        StoreContext.set(storeId);
        when(catalog.requireTracked(variantId)).thenReturn(new StockableVariant(variantId, UUID.randomUUID(), "Gin",
                null, "G", MeasureUnit.UN, true, null, null, true, true));
        when(repository.saveAndFlush(any(StockCount.class))).thenAnswer(inv -> inv.getArgument(0));
        when(queries.names(any())).thenReturn(Map.of(variantId, "Gin"));
        when(ledger.applyAll(any())).thenReturn(List.of());
        when(balances.findByStoreIdAndVariantIdIn(any(), any())).thenReturn(List.of());
    }

    @AfterEach
    void tearDown() {
        TenantContext.clear();
        StoreContext.clear();
    }

    @Test
    void createUpdateApplyCancel() {
        var created = service.create(new CountRequest("giro", List.of(new CountRequest.Item(variantId,
                new BigDecimal("3"))), null));
        assertThat(created.status()).isEqualTo(CountStatus.DRAFT);

        StockCount stored = capture();
        ReflectionTestUtils.setField(stored, "version", 1L);
        when(repository.findByIdAndTenantId(stored.getId(), tenantId)).thenReturn(Optional.of(stored));
        assertThat(service.update(stored.getId(), new CountRequest("ok", List.of(new CountRequest.Item(variantId,
                new BigDecimal("4"))), 1L)).notes()).isEqualTo("ok");

        StockBalance onHand = new StockBalance(tenantId, storeId, variantId);
        onHand.applyInbound(new BigDecimal("1"), new BigDecimal("2"));
        when(balances.findByStoreIdAndVariantIdIn(any(), any())).thenReturn(List.of(onHand));
        assertThat(service.apply(stored.getId()).status()).isEqualTo(CountStatus.APPLIED);
        assertThatThrownBy(() -> service.apply(stored.getId())).isInstanceOf(BusinessRuleException.class);

        StockCount draft = new StockCount(tenantId, storeId, "INV-2", null);
        draft.addItem(variantId, BigDecimal.ONE, new BigDecimal("1"));
        when(repository.findByIdAndTenantId(draft.getId(), tenantId)).thenReturn(Optional.of(draft));
        assertThat(service.cancel(draft.getId()).status()).isEqualTo(CountStatus.CANCELLED);

        when(repository.findByStoreId(any(), any())).thenReturn(new PageImpl<>(List.of(stored)));
        assertThat(service.list(null, PageRequest.of(0, 10)).content()).hasSize(1);
        when(repository.findByStoreIdAndStatus(any(), any(), any())).thenReturn(new PageImpl<>(List.of(stored)));
        assertThat(service.list(CountStatus.APPLIED, PageRequest.of(0, 10)).content()).hasSize(1);
        assertThat(service.get(stored.getId()).id()).isEqualTo(stored.getId());
    }

    @Test
    void rejectsRepeatMissingCountedAndOtherStore() {
        assertThatThrownBy(() -> service.create(new CountRequest(null, List.of(
                new CountRequest.Item(variantId, BigDecimal.ONE),
                new CountRequest.Item(variantId, BigDecimal.ONE)), null)))
                .isInstanceOf(BusinessRuleException.class);

        StockCount draft = new StockCount(tenantId, storeId, "INV-3", null);
        draft.addItem(variantId, BigDecimal.ONE, null);
        when(repository.findByIdAndTenantId(draft.getId(), tenantId)).thenReturn(Optional.of(draft));
        assertThatThrownBy(() -> service.apply(draft.getId())).isInstanceOf(BusinessRuleException.class);

        UUID missing = UUID.randomUUID();
        when(repository.findByIdAndTenantId(missing, tenantId)).thenReturn(Optional.empty());
        when(crossTenantGuard.notFound("STOCK_COUNT", missing, "Inventário"))
                .thenReturn(new ResourceNotFoundException("Inventário"));
        assertThatThrownBy(() -> service.get(missing)).isInstanceOf(ResourceNotFoundException.class);

        StockCount otherStore = new StockCount(tenantId, UUID.randomUUID(), "INV-x", null);
        when(repository.findByIdAndTenantId(otherStore.getId(), tenantId)).thenReturn(Optional.of(otherStore));
        when(crossTenantGuard.notFound("STOCK_COUNT", otherStore.getId(), "Inventário"))
                .thenReturn(new ResourceNotFoundException("Inventário"));
        assertThatThrownBy(() -> service.get(otherStore.getId())).isInstanceOf(ResourceNotFoundException.class);
    }

    private StockCount capture() {
        var captor = org.mockito.ArgumentCaptor.forClass(StockCount.class);
        org.mockito.Mockito.verify(repository, org.mockito.Mockito.atLeastOnce()).saveAndFlush(captor.capture());
        return captor.getValue();
    }
}
