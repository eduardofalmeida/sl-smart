package com.slsmart.dining.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.slsmart.dining.domain.DiningTable;
import com.slsmart.dining.domain.Tab;
import com.slsmart.dining.domain.TabType;
import com.slsmart.dining.dto.CloseTableRequest;
import com.slsmart.dining.dto.CloseTableResponse;
import com.slsmart.sales.domain.PaymentKind;
import com.slsmart.sales.domain.PaymentMethod;
import com.slsmart.sales.dto.SalePaymentRequest;
import com.slsmart.sales.service.IdempotencyService;
import com.slsmart.sales.service.PaymentMethodService;
import com.slsmart.shared.exception.BusinessRuleException;
import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;
import java.util.function.Supplier;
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
class TableBillingServiceTest {

    @Mock private DiningTableService tables;
    @Mock private TabService tabService;
    @Mock private PaymentMethodService paymentMethods;
    @Mock private IdempotencyService idempotency;
    @Mock private ApplicationEventPublisher events;

    private TableBillingService service;
    private final UUID tenantId = UUID.randomUUID();
    private final UUID storeId = UUID.randomUUID();
    private DiningTable table;

    @BeforeEach
    void setUp() {
        service = new TableBillingService(tables, tabService, paymentMethods, idempotency, events);
        table = new DiningTable(tenantId, storeId, "Mesa 5", 6, 0, 0);
        when(tables.load(table.getId())).thenReturn(table);
        when(tables.lock(table.getId())).thenReturn(table);
        when(idempotency.run(any(), any(), eq(CloseTableResponse.class), any(), any(), any())).thenAnswer(invocation -> {
            Supplier<?> action = invocation.getArgument(5);
            return action.get();
        });
        // Cada comanda fechada devolve a própria resposta; aqui basta uma sem venda.
        when(tabService.persistClose(any(), any())).thenReturn(org.mockito.Mockito.mock(
                com.slsmart.dining.dto.TabResponse.class));
    }

    @Test
    void allocatesPaymentsInOrderSplittingOneAndKeepingTheChangeOnItsLastPart() {
        UUID card = UUID.randomUUID();
        UUID cash = UUID.randomUUID();
        List<List<SalePaymentRequest>> shares = TableBillingService.allocate(
                List.of(new BigDecimal("49.90"), new BigDecimal("8.90")),
                List.of(new SalePaymentRequest(card, new BigDecimal("30.00"), null),
                        new SalePaymentRequest(cash, new BigDecimal("28.80"), new BigDecimal("50.00"))));
        assertThat(shares).hasSize(2);
        assertThat(shares.get(0)).containsExactly(
                new SalePaymentRequest(card, new BigDecimal("30.00"), null),
                new SalePaymentRequest(cash, new BigDecimal("19.90"), null));
        assertThat(shares.get(1)).containsExactly(new SalePaymentRequest(cash, new BigDecimal("8.90"),
                new BigDecimal("30.10")));

        assertThatThrownBy(() -> TableBillingService.allocate(List.of(new BigDecimal("10.00")),
                List.of(new SalePaymentRequest(cash, new BigDecimal("9.99"), null))))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessageContaining("total da mesa");
    }

    @Test
    void refusesToSplitAPaymentThatNeedsConfirmation() {
        when(tables.openTabs(table.getId())).thenReturn(List.of(tab("João", "49.90"), tab("Maria", "8.90")));
        PaymentMethod pix = new PaymentMethod(tenantId, "PIX integrado", PaymentKind.PIX, false, true, 1);
        when(paymentMethods.requireActive(pix.getId())).thenReturn(pix);
        CloseTableRequest request = new CloseTableRequest(null,
                List.of(new SalePaymentRequest(pix.getId(), new BigDecimal("58.80"), null)), null);
        assertThatThrownBy(() -> service.close(table.getId(), request, "k1"))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessageContaining("separadamente");
        verify(tabService, never()).persistClose(any(), any());
    }

    @Test
    void closesOnlyTheChosenTabsAndRejectsOthers() {
        Tab joao = tab("João", "49.90");
        Tab maria = tab("Maria", "8.90");
        Tab empty = new Tab(tenantId, storeId, TabType.TABLE, "C-3", table.getId(), null, "Vazia", null, null, 1, null);
        when(tables.openTabs(table.getId())).thenReturn(List.of(joao, maria, empty));
        UUID cash = UUID.randomUUID();
        when(paymentMethods.requireActive(cash)).thenReturn(new PaymentMethod(tenantId, "Dinheiro", PaymentKind.CASH,
                true, false, 0));

        CloseTableResponse closed = service.close(table.getId(), new CloseTableRequest(List.of(maria.getId()),
                List.of(new SalePaymentRequest(cash, new BigDecimal("8.90"), null)), " fim "), "k2");
        assertThat(closed.total()).isEqualByComparingTo("8.90");
        verify(tabService).persistClose(eq(maria.getId()), any());
        verify(tabService, never()).persistClose(eq(joao.getId()), any());

        assertThatThrownBy(() -> service.close(table.getId(), new CloseTableRequest(List.of(empty.getId()),
                List.of(new SalePaymentRequest(cash, new BigDecimal("1.00"), null)), null), "k3"))
                .isInstanceOf(BusinessRuleException.class);
        when(tables.openTabs(table.getId())).thenReturn(List.of(empty));
        assertThatThrownBy(() -> service.close(table.getId(), new CloseTableRequest(null,
                List.of(new SalePaymentRequest(cash, new BigDecimal("1.00"), null)), null), "k4"))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessageContaining("não tem comandas");
    }

    @Test
    void tableCheckAndSummary() {
        when(tables.openTabs(table.getId())).thenReturn(List.of());
        assertThatThrownBy(() -> service.requestCheck(table.getId())).isInstanceOf(BusinessRuleException.class);

        Tab joao = tab("João", "49.90");
        Tab maria = tab("Maria", "8.90");
        when(tables.openTabs(table.getId())).thenReturn(List.of(joao, maria));
        var checked = service.requestCheck(table.getId());
        verify(tabService).requestCheck(joao.getId());
        verify(tabService).requestCheck(maria.getId());
        assertThat(checked.tabs()).hasSize(2);

        var summary = service.tabs(table.getId());
        assertThat(summary.tableName()).isEqualTo("Mesa 5");
        assertThat(summary.subtotal()).isEqualByComparingTo("58.80");
        assertThat(summary.total()).isEqualByComparingTo("58.80");
        assertThat(summary.serviceFee()).isEqualByComparingTo("0");
    }

    private Tab tab(String guest, String price) {
        Tab tab = new Tab(tenantId, storeId, TabType.TABLE, "C-" + guest, table.getId(), UUID.randomUUID(), guest,
                null, null, 1, null);
        tab.addItem(UUID.randomUUID(), UUID.randomUUID(), "Item", BigDecimal.ONE, new BigDecimal(price), null, false);
        return tab;
    }
}
