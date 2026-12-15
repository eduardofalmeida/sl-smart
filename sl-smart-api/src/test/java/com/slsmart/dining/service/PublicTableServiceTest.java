package com.slsmart.dining.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

import com.slsmart.catalog.service.StorePricingService;
import com.slsmart.dining.repository.DiningTableRepository;
import com.slsmart.dining.repository.TabRepository;
import com.slsmart.shared.exception.ResourceNotFoundException;
import com.slsmart.shared.web.PageResponse;
import com.slsmart.tenant.repository.StoreRepository;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class PublicTableServiceTest {

    @Mock private DiningTableRepository tables;
    @Mock private TabRepository tabs;
    @Mock private StoreRepository stores;
    @Mock private StorePricingService pricing;
    @Mock private TabService tabService;
    @Mock private com.slsmart.sales.service.IdempotencyService idempotency;
    private PublicTableService service;

    @BeforeEach
    void setUp() {
        service = new PublicTableService(tables, tabs, stores, pricing, tabService, idempotency,
                Clock.fixed(Instant.parse("2026-10-30T18:00:00Z"), ZoneOffset.UTC));
    }

    @Test
    void unknownTokenIsNotFound() {
        when(tables.findByQrToken(any())).thenReturn(Optional.empty());
        assertThatThrownBy(() -> service.get("missing")).isInstanceOf(ResourceNotFoundException.class);
    }

    @Test
    void listsMenuForActiveTable() {
        var table = new com.slsmart.dining.domain.DiningTable(java.util.UUID.randomUUID(),
                java.util.UUID.randomUUID(), "Mesa 1", 4, 10, 10);
        var store = new com.slsmart.tenant.domain.Store(table.getTenantId(), "Adega", "adega",
                com.slsmart.tenant.domain.StoreType.ADEGA, "America/Sao_Paulo");
        org.springframework.test.util.ReflectionTestUtils.setField(store, "id", table.getStoreId());
        when(tables.findByQrToken(table.getQrToken())).thenReturn(Optional.of(table));
        when(stores.findById(table.getStoreId())).thenReturn(Optional.of(store));
        when(tabs.findByDiningTableIdAndStatusIn(any(), any())).thenReturn(Optional.empty());
        when(pricing.items(any(), any(), any(), any())).thenReturn(new PageResponse<>(List.of(), 0, 20, 0, 0));
        var view = service.get(table.getQrToken());
        assertThat(view.tableName()).isEqualTo("Mesa 1");
        assertThat(view.storeSlug()).isEqualTo("adega");
    }
}
