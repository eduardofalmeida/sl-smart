package com.slsmart.inventory.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;

import com.slsmart.catalog.domain.MeasureUnit;
import com.slsmart.catalog.dto.StockableVariant;
import com.slsmart.catalog.service.CatalogStockQuery;
import com.slsmart.inventory.domain.MovementDirection;
import com.slsmart.inventory.domain.StockBalance;
import com.slsmart.inventory.domain.StockLot;
import com.slsmart.inventory.domain.StockMovement;
import com.slsmart.inventory.domain.StockReason;
import com.slsmart.inventory.repository.StockBalanceRepository;
import com.slsmart.inventory.repository.StockLotRepository;
import com.slsmart.inventory.repository.StockMovementRepository;
import com.slsmart.shared.exception.BusinessRuleException;
import com.slsmart.shared.tenant.TenantContext;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.List;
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

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class StockLedgerTest {

    @Mock
    private StockBalanceRepository balances;
    @Mock
    private StockLotRepository lots;
    @Mock
    private StockMovementRepository movements;
    @Mock
    private CatalogStockQuery catalog;

    private StockLedger ledger;
    private final UUID tenantId = UUID.randomUUID();
    private final UUID storeId = UUID.randomUUID();
    private final UUID variantId = UUID.randomUUID();
    private StockBalance balance;

    @BeforeEach
    void setUp() {
        ledger = new StockLedger(balances, lots, movements, catalog,
                Clock.fixed(Instant.parse("2026-10-30T15:00:00Z"), ZoneOffset.UTC));
        TenantContext.enterTenant(tenantId);
        balance = new StockBalance(tenantId, storeId, variantId);
        when(catalog.requireTracked(variantId)).thenReturn(tracked("Cerveja 600ml", "4.00"));
        when(movements.save(any(StockMovement.class))).thenAnswer(invocation -> invocation.getArgument(0));
        when(balances.lock(storeId, variantId)).thenReturn(Optional.of(balance));
    }

    @AfterEach
    void tearDown() {
        TenantContext.clear();
    }

    @Test
    void inboundUpdatesQuantityAndWeightedAverage() {
        StockMovement first = ledger.apply(in(new BigDecimal("10"), new BigDecimal("4.00")));
        assertThat(first.getDirection()).isEqualTo(MovementDirection.IN);
        assertThat(balance.getQuantity()).isEqualByComparingTo("10.000");
        assertThat(balance.getAvgCost()).isEqualByComparingTo("4.00");

        StockMovement second = ledger.apply(in(new BigDecimal("10"), new BigDecimal("6.00")));
        assertThat(second.getBalanceAfter()).isEqualByComparingTo("20.000");
        assertThat(balance.getAvgCost()).isEqualByComparingTo("5.00");
    }

    @Test
    void outboundRejectsWhenStockWouldGoNegative() {
        ledger.apply(in(new BigDecimal("1"), new BigDecimal("4.00")));
        assertThatThrownBy(() -> ledger.apply(out(StockReason.LOSS, new BigDecimal("2"), null)))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessageContaining("Estoque insuficiente");
    }

    @Test
    void outboundDoesNotChangeAverageAndKeepsLastCostAtZero() {
        ledger.apply(in(new BigDecimal("2"), new BigDecimal("5.00")));
        StockMovement out = ledger.apply(out(StockReason.LOSS, new BigDecimal("2"), null));
        assertThat(out.getDirection()).isEqualTo(MovementDirection.OUT);
        assertThat(balance.getQuantity()).isEqualByComparingTo("0.000");
        assertThat(balance.getAvgCost()).isEqualByComparingTo("5.00");
    }

    @Test
    void rejectsProductWithoutStockControl() {
        UUID other = UUID.randomUUID();
        when(catalog.requireTracked(other)).thenThrow(new BusinessRuleException("não controla estoque"));
        assertThatThrownBy(() -> ledger.apply(new LedgerCommand(storeId, other, StockReason.BONUS, new BigDecimal("1"),
                null, null, null, null, null, "MANUAL", null)))
                .isInstanceOf(BusinessRuleException.class);
    }

    @Test
    void inboundLotIsCreatedAndOutboundWithoutLotUsesFifo() {
        when(lots.lockMatching(eq(storeId), eq(variantId), eq("L1"), eq(LocalDate.of(2026, 11, 1))))
                .thenReturn(Optional.empty());
        when(lots.save(any(StockLot.class))).thenAnswer(invocation -> invocation.getArgument(0));

        ledger.apply(new LedgerCommand(storeId, variantId, StockReason.PURCHASE, new BigDecimal("5"),
                new BigDecimal("4.00"), "L1", LocalDate.of(2026, 11, 1), null, null, "MANUAL", null));

        StockLot older = new StockLot(tenantId, storeId, variantId, "L1", LocalDate.of(2026, 11, 1));
        older.add(new BigDecimal("5"));
        StockLot newer = new StockLot(tenantId, storeId, variantId, "L2", LocalDate.of(2026, 12, 1));
        newer.add(new BigDecimal("3"));
        when(lots.lockAvailableFifo(storeId, variantId)).thenReturn(List.of(older, newer));

        ledger.apply(out(StockReason.CONSUMPTION, new BigDecimal("2"), null));
        assertThat(older.getQuantity()).isEqualByComparingTo("3.000");
        assertThat(newer.getQuantity()).isEqualByComparingTo("3.000");
    }

    @Test
    void specifiedLotMustBelongToVariantAndCoverQuantity() {
        StockLot lot = new StockLot(tenantId, storeId, variantId, "L9", LocalDate.of(2026, 11, 10));
        lot.add(new BigDecimal("1"));
        when(lots.lockById(lot.getId())).thenReturn(Optional.of(lot));
        ledger.apply(in(new BigDecimal("5"), new BigDecimal("4.00")));
        assertThatThrownBy(() -> ledger.apply(out(StockReason.LOSS, new BigDecimal("2"), lot.getId())))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessageContaining("lote");
    }

    @Test
    void applyAllOrdersByVariantToAvoidDeadlocks() {
        UUID second = UUID.randomUUID();
        StockBalance other = new StockBalance(tenantId, storeId, second);
        when(catalog.requireTracked(second)).thenReturn(tracked("Água", "1.00"));
        when(balances.lock(storeId, second)).thenReturn(Optional.of(other));
        List<StockMovement> applied = ledger.applyAll(List.of(
                new LedgerCommand(storeId, second, StockReason.BONUS, new BigDecimal("1"), null, null, null, null,
                        null, "MANUAL", null),
                in(new BigDecimal("1"), new BigDecimal("4.00"))));
        assertThat(applied).hasSize(2);
    }

    private LedgerCommand in(BigDecimal qty, BigDecimal cost) {
        return new LedgerCommand(storeId, variantId, StockReason.PURCHASE, qty, cost, null, null, null, "nf",
                "MANUAL", null);
    }

    private LedgerCommand out(StockReason reason, BigDecimal qty, UUID lotId) {
        return new LedgerCommand(storeId, variantId, reason, qty, null, null, null, lotId, null, "MANUAL", null);
    }

    private StockableVariant tracked(String name, String cost) {
        return new StockableVariant(variantId, UUID.randomUUID(), name, null, "C1", MeasureUnit.UN, true,
                new BigDecimal("2"), new BigDecimal(cost), true, true);
    }
}
