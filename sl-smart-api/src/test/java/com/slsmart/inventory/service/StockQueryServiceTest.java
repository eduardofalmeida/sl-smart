package com.slsmart.inventory.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.when;

import com.slsmart.catalog.domain.MeasureUnit;
import com.slsmart.catalog.dto.StockableVariant;
import com.slsmart.catalog.service.CatalogStockQuery;
import com.slsmart.inventory.domain.StockBalance;
import com.slsmart.inventory.domain.StockLot;
import com.slsmart.inventory.repository.StockBalanceRepository;
import com.slsmart.inventory.repository.StockLotRepository;
import com.slsmart.shared.tenant.StoreContext;
import com.slsmart.shared.tenant.TenantContext;
import com.slsmart.tenant.service.StoreService;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Set;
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
class StockQueryServiceTest {

    @Mock
    private CatalogStockQuery catalog;
    @Mock
    private StockBalanceRepository balances;
    @Mock
    private StockLotRepository lots;
    @Mock
    private StoreService storeService;

    private StockQueryService service;
    private final UUID tenantId = UUID.randomUUID();
    private final UUID storeId = UUID.randomUUID();
    private final UUID variantId = UUID.randomUUID();

    @BeforeEach
    void setUp() {
        service = new StockQueryService(catalog, balances, lots, storeService,
                Clock.fixed(Instant.parse("2026-10-30T15:00:00Z"), ZoneOffset.UTC));
        TenantContext.enterTenant(tenantId);
        StoreContext.set(storeId);
    }

    @AfterEach
    void tearDown() {
        TenantContext.clear();
        StoreContext.clear();
    }

    @Test
    void listsBalancesAlertsAndNames() {
        StockableVariant variant = new StockableVariant(variantId, UUID.randomUUID(), "Gin", null, "G1",
                MeasureUnit.UN, true, new BigDecimal("10"), new BigDecimal("8"), true, true);
        StockBalance balance = new StockBalance(tenantId, storeId, variantId);
        balance.applyInbound(new BigDecimal("2"), new BigDecimal("8"));
        when(catalog.searchTracked(any(), any())).thenReturn(new PageImpl<>(List.of(variant)));
        when(balances.findByStoreIdAndVariantIdIn(eq(storeId), any())).thenReturn(List.of(balance));
        when(lots.findByStoreIdAndVariantIdInAndQuantityGreaterThanOrderByExpiryDateAscCreatedAtAsc(any(), any(), any()))
                .thenReturn(List.of());

        var page = service.listBalances(null, false, PageRequest.of(0, 20));
        assertThat(page.content()).hasSize(1);
        assertThat(page.content().get(0).lowStock()).isTrue();
        when(balances.lowStock(eq(storeId), isNull(), any())).thenReturn(new PageImpl<>(List.of(balance)));
        when(catalog.findByIds(any())).thenReturn(List.of(variant));
        assertThat(service.listBalances(null, true, PageRequest.of(0, 20)).content()).hasSize(1);

        when(storeService.timezoneOf(storeId)).thenReturn(ZoneOffset.UTC);
        StockLot expired = new StockLot(tenantId, storeId, variantId, "L1", LocalDate.of(2026, 10, 1));
        expired.add(new BigDecimal("1"));
        StockLot soon = new StockLot(tenantId, storeId, variantId, "L2", LocalDate.of(2026, 11, 2));
        soon.add(new BigDecimal("1"));
        when(lots.findByStoreIdAndQuantityGreaterThanAndExpiryDateLessThanEqualOrderByExpiryDateAsc(any(), any(), any()))
                .thenReturn(List.of(expired, soon));
        var alerts = service.alerts();
        assertThat(alerts.lowStock()).hasSize(1);
        assertThat(alerts.expiringLots()).hasSize(2);
        assertThat(alerts.expiringLots().get(0).expired()).isTrue();

        when(catalog.findByIds(Set.of(variantId))).thenReturn(List.of(variant));
        assertThat(service.names(Set.of(variantId))).containsEntry(variantId, "Gin");
        assertThat(service.listBalances("x", false, PageRequest.of(0, 20)).content()).isNotNull();
    }

    @Test
    void emptyCatalogYieldsEmptyBalances() {
        when(catalog.searchTracked(any(), any())).thenReturn(new PageImpl<>(List.of()));
        assertThat(service.listBalances(null, false, PageRequest.of(0, 20)).content()).isEmpty();
        when(storeService.timezoneOf(storeId)).thenReturn(ZoneOffset.UTC);
        when(balances.lowStock(eq(storeId), isNull(), any())).thenReturn(new PageImpl<>(List.of()));
        when(lots.findByStoreIdAndQuantityGreaterThanAndExpiryDateLessThanEqualOrderByExpiryDateAsc(any(), any(), any()))
                .thenReturn(List.of());
        assertThat(service.alerts().lowStock()).isEmpty();
    }
}
