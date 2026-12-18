package com.slsmart.inventory.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

import com.slsmart.catalog.domain.MeasureUnit;
import com.slsmart.catalog.dto.StockableVariant;
import com.slsmart.catalog.service.CatalogStockQuery;
import com.slsmart.inventory.domain.PurchaseOrder;
import com.slsmart.inventory.domain.PurchaseStatus;
import com.slsmart.inventory.domain.Supplier;
import com.slsmart.inventory.dto.PurchaseOrderRequest;
import com.slsmart.inventory.dto.ReceivePurchaseRequest;
import com.slsmart.inventory.repository.PurchaseOrderRepository;
import com.slsmart.shared.exception.BusinessRuleException;
import com.slsmart.shared.exception.ResourceNotFoundException;
import com.slsmart.shared.tenant.CrossTenantGuard;
import com.slsmart.shared.tenant.StoreContext;
import com.slsmart.shared.tenant.TenantContext;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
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
class PurchaseOrderServiceTest {

    @Mock
    private PurchaseOrderRepository repository;
    @Mock
    private SupplierService suppliers;
    @Mock
    private CatalogStockQuery catalog;
    @Mock
    private StockLedger ledger;
    @Mock
    private StockQueryService queries;
    @Mock
    private com.slsmart.finance.service.CustomerFinanceService finance;
    @Mock
    private CrossTenantGuard crossTenantGuard;
    @Mock
    private ApplicationEventPublisher events;
    @Mock
    private VariantSupplierService variantSuppliers;

    private PurchaseOrderService service;
    private final UUID tenantId = UUID.randomUUID();
    private final UUID storeId = UUID.randomUUID();
    private final UUID variantId = UUID.randomUUID();
    private Supplier supplier;

    @BeforeEach
    void setUp() {
        service = new PurchaseOrderService(repository, suppliers, catalog, ledger, queries, finance, crossTenantGuard,
                events, Clock.fixed(Instant.parse("2026-10-30T15:00:00Z"), ZoneOffset.UTC), variantSuppliers);
        TenantContext.enterTenant(tenantId);
        StoreContext.set(storeId);
        supplier = new Supplier(tenantId, "Ambev", null, null, null, null, null, null);
        when(suppliers.requireActive(supplier.getId())).thenReturn(supplier);
        when(suppliers.load(supplier.getId())).thenReturn(supplier);
        when(catalog.requireTracked(variantId)).thenReturn(new StockableVariant(variantId, UUID.randomUUID(), "Cerveja",
                null, "C", MeasureUnit.UN, true, null, new BigDecimal("4"), true, true));
        when(repository.saveAndFlush(any(PurchaseOrder.class))).thenAnswer(inv -> inv.getArgument(0));
        when(queries.names(any())).thenReturn(Map.of(variantId, "Cerveja"));
        when(ledger.applyAll(any())).thenReturn(List.of());
    }

    @AfterEach
    void tearDown() {
        TenantContext.clear();
        StoreContext.clear();
    }

    @Test
    void createSendReceivePartialAndCancel() {
        var created = service.create(new PurchaseOrderRequest(supplier.getId(), LocalDate.of(2026, 11, 1), "obs",
                List.of(new PurchaseOrderRequest.Item(variantId, new BigDecimal("10"), new BigDecimal("4.50"))), null));
        assertThat(created.status()).isEqualTo(PurchaseStatus.DRAFT);

        PurchaseOrder stored = capture();
        ReflectionTestUtils.setField(stored, "version", 1L);
        when(repository.findByIdAndTenantId(stored.getId(), tenantId)).thenReturn(Optional.of(stored));
        assertThat(service.update(stored.getId(), new PurchaseOrderRequest(supplier.getId(), null, null,
                List.of(new PurchaseOrderRequest.Item(variantId, new BigDecimal("8"), new BigDecimal("4.00"))), 1L))
                .items()).hasSize(1);
        assertThat(service.send(stored.getId()).status()).isEqualTo(PurchaseStatus.SENT);

        UUID itemId = stored.getItems().get(0).getId();
        assertThat(service.receive(stored.getId(), new ReceivePurchaseRequest(List.of(
                new ReceivePurchaseRequest.Item(itemId, new BigDecimal("3"), "L1", LocalDate.of(2026, 12, 1)))))
                .status()).isEqualTo(PurchaseStatus.PARTIALLY_RECEIVED);
        assertThat(service.receive(stored.getId(), new ReceivePurchaseRequest(List.of(
                new ReceivePurchaseRequest.Item(itemId, new BigDecimal("5"), null, null))))
                .status()).isEqualTo(PurchaseStatus.RECEIVED);
        assertThatThrownBy(() -> service.cancel(stored.getId())).isInstanceOf(BusinessRuleException.class);

        PurchaseOrder draft = new PurchaseOrder(tenantId, storeId, supplier.getId(), "PC-2", null, null);
        draft.addItem(variantId, BigDecimal.ONE, new BigDecimal("1"));
        when(repository.findByIdAndTenantId(draft.getId(), tenantId)).thenReturn(Optional.of(draft));
        assertThat(service.cancel(draft.getId()).status()).isEqualTo(PurchaseStatus.CANCELLED);

        when(repository.findByStoreId(any(), any())).thenReturn(new PageImpl<>(List.of(stored)));
        assertThat(service.list(null, PageRequest.of(0, 10)).content()).hasSize(1);
        when(repository.findByStoreIdAndStatus(any(), any(), any())).thenReturn(new PageImpl<>(List.of(stored)));
        assertThat(service.list(PurchaseStatus.RECEIVED, PageRequest.of(0, 10)).content()).hasSize(1);
        assertThat(service.get(stored.getId()).supplierName()).isEqualTo("Ambev");
    }

    @Test
    void rejectsRepeatOverReceiveAndMissing() {
        assertThatThrownBy(() -> service.create(new PurchaseOrderRequest(supplier.getId(), null, null, List.of(
                new PurchaseOrderRequest.Item(variantId, BigDecimal.ONE, BigDecimal.ONE),
                new PurchaseOrderRequest.Item(variantId, BigDecimal.ONE, BigDecimal.ONE)), null)))
                .isInstanceOf(BusinessRuleException.class);

        PurchaseOrder order = new PurchaseOrder(tenantId, storeId, supplier.getId(), "PC-3", null, null);
        order.addItem(variantId, new BigDecimal("2"), new BigDecimal("1"));
        order.send();
        when(repository.findByIdAndTenantId(order.getId(), tenantId)).thenReturn(Optional.of(order));
        UUID itemId = order.getItems().get(0).getId();
        assertThatThrownBy(() -> service.receive(order.getId(), new ReceivePurchaseRequest(List.of(
                new ReceivePurchaseRequest.Item(itemId, new BigDecimal("9"), null, null)))))
                .isInstanceOf(BusinessRuleException.class);
        assertThatThrownBy(() -> service.receive(order.getId(), new ReceivePurchaseRequest(List.of(
                new ReceivePurchaseRequest.Item(UUID.randomUUID(), BigDecimal.ONE, null, null)))))
                .isInstanceOf(BusinessRuleException.class);
        assertThatThrownBy(() -> service.update(order.getId(), new PurchaseOrderRequest(supplier.getId(), null, null,
                List.of(new PurchaseOrderRequest.Item(variantId, BigDecimal.ONE, BigDecimal.ONE)), 0L)))
                .isInstanceOf(BusinessRuleException.class);
        assertThatThrownBy(() -> service.send(order.getId())).isInstanceOf(BusinessRuleException.class);

        UUID missing = UUID.randomUUID();
        when(repository.findByIdAndTenantId(missing, tenantId)).thenReturn(Optional.empty());
        when(crossTenantGuard.notFound("PURCHASE_ORDER", missing, "Pedido de compra"))
                .thenReturn(new ResourceNotFoundException("Pedido de compra"));
        assertThatThrownBy(() -> service.get(missing)).isInstanceOf(ResourceNotFoundException.class);
    }

    private PurchaseOrder capture() {
        var captor = org.mockito.ArgumentCaptor.forClass(PurchaseOrder.class);
        org.mockito.Mockito.verify(repository, org.mockito.Mockito.atLeastOnce()).saveAndFlush(captor.capture());
        return captor.getValue();
    }
}
