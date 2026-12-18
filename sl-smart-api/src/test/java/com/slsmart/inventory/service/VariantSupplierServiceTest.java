package com.slsmart.inventory.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.slsmart.catalog.domain.MeasureUnit;
import com.slsmart.catalog.dto.StockableVariant;
import com.slsmart.catalog.service.CatalogStockQuery;
import com.slsmart.inventory.domain.VariantSupplier;
import com.slsmart.inventory.dto.PurchaseOrderRequest;
import com.slsmart.inventory.dto.VariantSupplierRequest;
import com.slsmart.inventory.repository.VariantSupplierRepository;
import com.slsmart.shared.exception.ApiException;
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

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class VariantSupplierServiceTest {

    @Mock
    private VariantSupplierRepository repository;
    @Mock
    private SupplierService suppliers;
    @Mock
    private CatalogStockQuery catalog;
    @Mock
    private ApplicationEventPublisher events;

    private VariantSupplierService service;
    private final UUID tenantId = UUID.randomUUID();
    private final UUID variantId = UUID.randomUUID();

    @BeforeEach
    void setUp() {
        service = new VariantSupplierService(repository, suppliers, catalog, events,
                Clock.fixed(Instant.parse("2026-12-10T12:00:00Z"), ZoneOffset.UTC));
        TenantContext.enterTenant(tenantId);
        when(repository.save(any(VariantSupplier.class))).thenAnswer(invocation -> invocation.getArgument(0));
        when(suppliers.names(any())).thenReturn(Map.of());
    }

    @AfterEach
    void tearDown() {
        TenantContext.clear();
    }

    @Test
    void rejectsRepeatedSupplierHalfPackagingAndTwoPreferred() {
        UUID supplier = UUID.randomUUID();
        VariantSupplierRequest repeated = new VariantSupplierRequest(List.of(
                new VariantSupplierRequest.Link(supplier, true, null, MeasureUnit.CX, null, null),
                new VariantSupplierRequest.Link(supplier, true, null, null, null, null)));

        assertThatThrownBy(() -> service.replace(variantId, repeated))
                .isInstanceOfSatisfying(ApiException.class, error -> assertThat(error.getDetails())
                        .extracting(detail -> detail.field())
                        .contains("suppliers[1].supplierId", "suppliers[0].purchaseFactor", "suppliers"));
        verify(repository, never()).save(any());
    }

    @Test
    void singleSupplierBecomesPreferredAndKeepsLastCost() {
        UUID supplier = UUID.randomUUID();
        VariantSupplier existing = new VariantSupplier(tenantId, variantId, supplier);
        existing.recordReceipt(new BigDecimal("4.5"), Instant.EPOCH);
        when(repository.findByVariantIdOrderByPreferredDescCreatedAtAsc(variantId)).thenReturn(List.of(existing));

        var saved = service.replace(variantId, new VariantSupplierRequest(List.of(
                new VariantSupplierRequest.Link(supplier, null, " AB-1 ", MeasureUnit.CX, new BigDecimal("12"), 3))));

        assertThat(saved).singleElement().satisfies(link -> {
            assertThat(link.preferred()).isTrue();
            assertThat(link.supplierCode()).isEqualTo("AB-1");
            assertThat(link.lastCost()).isEqualByComparingTo("4.50");
            assertThat(link.purchaseFactor()).isEqualByComparingTo("12");
        });
    }

    @Test
    void receiptFromUnknownSupplierCreatesPreferredLinkOnlyWhenNoneExists() {
        UUID supplier = UUID.randomUUID();
        when(repository.findByVariantIdAndSupplierId(variantId, supplier)).thenReturn(Optional.empty());
        when(repository.existsByVariantIdAndPreferredTrue(variantId)).thenReturn(false);
        service.recordReceipt(supplier, variantId, new BigDecimal("5"));
        verify(repository).save(org.mockito.ArgumentMatchers.argThat(link -> link.isPreferred()
                && link.getLastCost().compareTo(new BigDecimal("5.00")) == 0));

        UUID second = UUID.randomUUID();
        when(repository.findByVariantIdAndSupplierId(variantId, second)).thenReturn(Optional.empty());
        when(repository.existsByVariantIdAndPreferredTrue(variantId)).thenReturn(true);
        service.recordReceipt(second, variantId, new BigDecimal("6"));
        verify(repository).save(org.mockito.ArgumentMatchers.argThat(link -> !link.isPreferred()
                && second.equals(link.getSupplierId())));
    }

    @Test
    void draftLineRoundsUpToWholeBoxesAndUsesLastCost() {
        VariantSupplier boxed = new VariantSupplier(tenantId, variantId, UUID.randomUUID());
        boxed.update(null, MeasureUnit.CX, new BigDecimal("12"), null);
        boxed.recordReceipt(new BigDecimal("2.50"), Instant.EPOCH);
        StockableVariant variant = new StockableVariant(variantId, UUID.randomUUID(), "Long neck", null, null,
                MeasureUnit.UN, true, BigDecimal.TEN, new BigDecimal("3.00"), true, true);

        PurchaseOrderRequest.Item boxes = ReplenishmentDraftService.item(variantId, new BigDecimal("13"), boxed, variant);
        assertThat(boxes.quantity()).isEqualByComparingTo("2");
        assertThat(boxes.unitCost()).isEqualByComparingTo("30.00");
        assertThat(boxes.packaged()).isTrue();

        VariantSupplier loose = new VariantSupplier(tenantId, variantId, UUID.randomUUID());
        PurchaseOrderRequest.Item units = ReplenishmentDraftService.item(variantId, new BigDecimal("7"), loose, variant);
        assertThat(units.quantity()).isEqualByComparingTo("7");
        assertThat(units.unitCost()).isEqualByComparingTo("3.00");
        assertThat(units.packaged()).isNull();
        assertThat(ReplenishmentMath.suggested(new BigDecimal("25"), BigDecimal.TEN)).isZero();
    }
}
