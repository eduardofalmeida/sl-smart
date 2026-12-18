package com.slsmart.dining.service;

import com.slsmart.cash.domain.CashSession;
import com.slsmart.dining.domain.DiningTable;
import com.slsmart.dining.domain.Tab;
import com.slsmart.dining.domain.TabItem;
import com.slsmart.dining.domain.TabStatus;
import com.slsmart.dining.dto.CloseTabRequest;
import com.slsmart.dining.dto.CloseTableRequest;
import com.slsmart.dining.dto.CloseTableResponse;
import com.slsmart.dining.dto.TabResponse;
import com.slsmart.dining.dto.TableTabsResponse;
import com.slsmart.sales.dto.SalePaymentRequest;
import com.slsmart.sales.service.IdempotencyService;
import com.slsmart.sales.service.PaymentMethodService;
import com.slsmart.shared.audit.AuditActions;
import com.slsmart.shared.audit.AuditEvent;
import com.slsmart.shared.exception.BusinessRuleException;
import com.slsmart.shared.validation.Normalizers;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Operações da mesa inteira quando ela tem várias comandas (D-125): pré-conta conjunta e fechamento
 * com um pagamento só, repartido em uma venda por comanda (cada uma mantém cliente, garçom e taxa).
 */
@Service
public class TableBillingService {

    private final DiningTableService tables;
    private final TabService tabService;
    private final PaymentMethodService paymentMethods;
    private final IdempotencyService idempotency;
    private final ApplicationEventPublisher events;

    public TableBillingService(DiningTableService tables, TabService tabService, PaymentMethodService paymentMethods,
                               IdempotencyService idempotency, ApplicationEventPublisher events) {
        this.tables = tables;
        this.tabService = tabService;
        this.paymentMethods = paymentMethods;
        this.idempotency = idempotency;
        this.events = events;
    }

    @Transactional(readOnly = true)
    public TableTabsResponse tabs(UUID tableId) {
        DiningTable table = tables.load(tableId);
        return summary(table, tables.openTabs(tableId));
    }

    /** Pré-conta da mesa: toda comanda aberta com itens passa a aguardar pagamento. */
    @Transactional
    public TableTabsResponse requestCheck(UUID tableId) {
        tables.lock(tableId);
        List<Tab> open = tables.openTabs(tableId);
        boolean any = false;
        for (Tab tab : open) {
            if (tab.getStatus() == TabStatus.OPEN && !tab.billableItems().isEmpty()) {
                tabService.requestCheck(tab.getId());
                any = true;
            }
        }
        if (!any && open.stream().noneMatch(tab -> tab.getStatus() == TabStatus.AWAITING_PAYMENT)) {
            throw new BusinessRuleException("A mesa não tem comandas com itens para a pré-conta.");
        }
        return summary(tables.load(tableId), tables.openTabs(tableId));
    }

    @Transactional
    public CloseTableResponse close(UUID tableId, CloseTableRequest request, String idempotencyKey) {
        return idempotency.run(idempotencyKey, Map.of("tableId", tableId, "body", request), CloseTableResponse.class,
                "POST", "/api/v1/dining-tables/" + tableId + "/close", () -> persistClose(tableId, request));
    }

    private CloseTableResponse persistClose(UUID tableId, CloseTableRequest request) {
        // Trava a mesa primeiro: nenhuma comanda nova entra nela enquanto o fechamento acontece.
        tables.lock(tableId);
        List<Tab> chosen = choose(tableId, request.tabIds());
        List<BigDecimal> totals = chosen.stream().map(TableBillingService::billableTotal).toList();
        if (chosen.size() > 1) {
            for (SalePaymentRequest payment : request.payments()) {
                if (paymentMethods.requireActive(payment.paymentMethodId()).isRequiresConfirmation()) {
                    throw new BusinessRuleException(
                            "Forma de pagamento com confirmação (como PIX integrado) não pode ser repartida. "
                                    + "Feche as comandas separadamente.");
                }
            }
        }
        List<List<SalePaymentRequest>> shares = allocate(totals, request.payments());
        String notes = Normalizers.text(request.notes());
        List<TabResponse> closed = new ArrayList<>();
        for (int index = 0; index < chosen.size(); index++) {
            closed.add(tabService.persistClose(chosen.get(index).getId(), new CloseTabRequest(null, null, null, null,
                    null, notes, shares.get(index), null)));
        }
        BigDecimal total = CashSession.money(totals.stream().reduce(BigDecimal.ZERO, BigDecimal::add));
        BigDecimal change = CashSession.money(closed.stream()
                .map(tab -> tab.sale() == null || tab.sale().changeAmount() == null ? BigDecimal.ZERO
                        : tab.sale().changeAmount())
                .reduce(BigDecimal.ZERO, BigDecimal::add));
        CloseTableResponse response = new CloseTableResponse(tableId, closed, total, change);
        events.publishEvent(AuditEvent.of(AuditActions.DINING_TABLE_CLOSED).entity(DiningTableService.ENTITY, tableId)
                .change(null, Map.of("tabIds", chosen.stream().map(Tab::getId).toList(), "total", total)).build());
        return response;
    }

    private List<Tab> choose(UUID tableId, List<UUID> tabIds) {
        List<Tab> open = tables.openTabs(tableId).stream().filter(tab -> !tab.billableItems().isEmpty()).toList();
        if (tabIds == null || tabIds.isEmpty()) {
            if (open.isEmpty()) {
                throw new BusinessRuleException("A mesa não tem comandas com itens para fechar.");
            }
            return open;
        }
        Set<UUID> wanted = new HashSet<>(tabIds);
        List<Tab> chosen = open.stream().filter(tab -> wanted.contains(tab.getId())).toList();
        if (chosen.size() != wanted.size()) {
            throw new BusinessRuleException("Uma ou mais comandas não estão abertas nesta mesa ou não têm itens.");
        }
        return chosen;
    }

    /** Total que a venda da comanda terá: itens a faturar mais a taxa de serviço deles (sem desconto). */
    static BigDecimal billableTotal(Tab tab) {
        List<TabItem> lines = tab.billableItems();
        BigDecimal items = lines.stream().map(TabItem::getLineTotal).reduce(BigDecimal.ZERO, BigDecimal::add);
        return CashSession.money(items.add(tab.serviceFeeFor(lines)));
    }

    /**
     * Reparte os pagamentos entre as comandas, na ordem: cada comanda consome os pagamentos até o
     * próprio total. Um pagamento pode ser dividido entre duas comandas; o troco em dinheiro fica na
     * parte que encerra aquele pagamento.
     */
    static List<List<SalePaymentRequest>> allocate(List<BigDecimal> totals, List<SalePaymentRequest> payments) {
        BigDecimal due = totals.stream().reduce(BigDecimal.ZERO, BigDecimal::add);
        BigDecimal paid = payments.stream().map(SalePaymentRequest::amount).reduce(BigDecimal.ZERO, BigDecimal::add);
        if (CashSession.money(due).compareTo(CashSession.money(paid)) != 0) {
            throw new BusinessRuleException("A soma dos pagamentos deve ser igual ao total da mesa.");
        }
        List<List<SalePaymentRequest>> shares = new ArrayList<>();
        int current = 0;
        BigDecimal left = payments.isEmpty() ? BigDecimal.ZERO : CashSession.money(payments.get(0).amount());
        for (BigDecimal total : totals) {
            List<SalePaymentRequest> share = new ArrayList<>();
            BigDecimal need = CashSession.money(total);
            while (need.signum() > 0) {
                SalePaymentRequest payment = payments.get(current);
                BigDecimal part = need.min(left);
                left = left.subtract(part);
                need = need.subtract(part);
                boolean last = left.signum() == 0;
                share.add(new SalePaymentRequest(payment.paymentMethodId(), part, last ? received(payment, part) : null));
                if (last && current + 1 < payments.size()) {
                    current++;
                    left = CashSession.money(payments.get(current).amount());
                }
            }
            shares.add(share);
        }
        return shares;
    }

    private static BigDecimal received(SalePaymentRequest payment, BigDecimal part) {
        if (payment.receivedAmount() == null) {
            return null;
        }
        return part.add(payment.receivedAmount().subtract(payment.amount()));
    }

    private TableTabsResponse summary(DiningTable table, List<Tab> open) {
        List<TabResponse> tabs = open.stream().map(tabService::toResponse).toList();
        BigDecimal subtotal = open.stream().map(Tab::subtotal).reduce(BigDecimal.ZERO, BigDecimal::add);
        BigDecimal fee = open.stream().map(Tab::serviceFee).reduce(BigDecimal.ZERO, BigDecimal::add);
        BigDecimal total = open.stream().map(Tab::total).reduce(BigDecimal.ZERO, BigDecimal::add);
        return new TableTabsResponse(table.getId(), table.getName(), table.getStatus(), tabs,
                CashSession.money(subtotal), CashSession.money(fee), CashSession.money(total));
    }
}
