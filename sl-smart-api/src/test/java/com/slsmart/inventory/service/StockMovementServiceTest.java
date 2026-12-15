package com.slsmart.inventory.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

import com.slsmart.inventory.domain.StockMovement;
import com.slsmart.inventory.domain.StockReason;
import com.slsmart.inventory.dto.MovementRequest;
import com.slsmart.inventory.repository.StockMovementRepository;
import com.slsmart.shared.exception.BusinessRuleException;
import com.slsmart.shared.tenant.StoreContext;
import com.slsmart.shared.tenant.TenantContext;
import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;

@ExtendWith(MockitoExtension.class)
class StockMovementServiceTest {

    @Mock
    private StockLedger ledger;
    @Mock
    private StockMovementRepository movements;
    @Mock
    private StockQueryService queries;
    @Mock
    private ApplicationEventPublisher events;

    private StockMovementService service;
    private final UUID tenantId = UUID.randomUUID();
    private final UUID storeId = UUID.randomUUID();
    private final UUID variantId = UUID.randomUUID();

    @BeforeEach
    void setUp() {
        service = new StockMovementService(ledger, movements, queries, events);
        TenantContext.enterTenant(tenantId);
        StoreContext.set(storeId);
    }

    @AfterEach
    void tearDown() {
        TenantContext.clear();
        StoreContext.clear();
    }

    @Test
    void createRejectsInternalReasonsAndListsFilters() {
        assertThatThrownBy(() -> service.create(new MovementRequest(variantId, StockReason.SALE, BigDecimal.ONE,
                null, null, null, null, null))).isInstanceOf(BusinessRuleException.class);
        assertThatThrownBy(() -> service.create(new MovementRequest(variantId, StockReason.TRANSFER_IN, BigDecimal.ONE,
                null, null, null, null, null))).isInstanceOf(BusinessRuleException.class);

        StockMovement saved = new StockMovement(tenantId, storeId, variantId, StockReason.LOSS, BigDecimal.ONE, null,
                BigDecimal.ZERO, BigDecimal.ZERO, null, null, null, "MANUAL", null, "quebra");
        when(ledger.apply(any())).thenReturn(saved);
        when(queries.names(Set.of(variantId))).thenReturn(Map.of(variantId, "Cerveja"));
        assertThat(service.create(new MovementRequest(variantId, StockReason.LOSS, BigDecimal.ONE, null, null, null,
                null, "quebra")).reason()).isEqualTo(StockReason.LOSS);

        when(movements.findByStoreId(any(), any())).thenReturn(new PageImpl<>(List.of(saved)));
        when(queries.names(Set.of(variantId))).thenReturn(Map.of(variantId, "Cerveja"));
        assertThat(service.list(null, null, PageRequest.of(0, 20)).content()).hasSize(1);

        when(movements.findByStoreIdAndVariantId(any(), any(), any())).thenReturn(new PageImpl<>(List.of(saved)));
        assertThat(service.list(variantId, null, PageRequest.of(0, 20)).content()).hasSize(1);
        when(movements.findByStoreIdAndReason(any(), any(), any())).thenReturn(new PageImpl<>(List.of(saved)));
        assertThat(service.list(null, StockReason.LOSS, PageRequest.of(0, 20)).content()).hasSize(1);
        when(movements.findByStoreIdAndVariantIdAndReason(any(), any(), any(), any()))
                .thenReturn(new PageImpl<>(List.of(saved)));
        assertThat(service.list(variantId, StockReason.LOSS, PageRequest.of(0, 20)).content()).hasSize(1);
    }
}
