package com.slsmart.reports.service;

import com.slsmart.audit.repository.AuditLogRepository;
import com.slsmart.cash.repository.CashSessionRepository;
import com.slsmart.delivery.repository.DeliveryOrderRepository;
import com.slsmart.finance.repository.AccountPayableRepository;
import com.slsmart.finance.repository.AccountReceivableRepository;
import com.slsmart.finance.repository.CommissionRepository;
import com.slsmart.identity.repository.AppUserRepository;
import com.slsmart.inventory.repository.StockBalanceRepository;
import com.slsmart.reports.dto.ReportKind;
import com.slsmart.reports.dto.ReportTable;
import com.slsmart.reports.repository.SaleItemReportRepository;
import com.slsmart.sales.repository.SaleRepository;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class ReportService {

    static final int MAX_ROWS = 1_000;

    private final SaleRepository sales;
    private final SaleItemReportRepository items;
    private final StockBalanceRepository balances;
    private final CashSessionRepository sessions;
    private final AccountReceivableRepository receivables;
    private final AccountPayableRepository payables;
    private final DeliveryOrderRepository deliveries;
    private final CommissionRepository commissions;
    private final AuditLogRepository auditLogs;
    private final AppUserRepository users;

    @SuppressWarnings("java:S107")
    public ReportService(SaleRepository sales, SaleItemReportRepository items, StockBalanceRepository balances,
                         CashSessionRepository sessions, AccountReceivableRepository receivables,
                         AccountPayableRepository payables, DeliveryOrderRepository deliveries,
                         CommissionRepository commissions, AuditLogRepository auditLogs, AppUserRepository users) {
        this.sales = sales;
        this.items = items;
        this.balances = balances;
        this.sessions = sessions;
        this.receivables = receivables;
        this.payables = payables;
        this.deliveries = deliveries;
        this.commissions = commissions;
        this.auditLogs = auditLogs;
        this.users = users;
    }

    @Transactional(readOnly = true)
    public ReportTable table(ReportKind kind, Instant from, Instant to, boolean allStores) {
        ReportScope scope = ReportScope.of(from, to, allStores);
        PageRequest page = PageRequest.of(0, MAX_ROWS);
        return switch (kind) {
            case SALES -> salesReport(scope, page);
            case PRODUCTS -> productsReport(scope, page);
            case STOCK -> stockReport(scope, page);
            case CASH -> cashReport(scope, page);
            case FINANCE -> financeReport(scope, page);
            case DELIVERY -> deliveryReport(scope, page);
            case COMMISSIONS -> commissionsReport(scope, page);
            case AUDIT -> auditReport(scope, page);
            case MARGIN -> marginReport(scope, page);
            case ABC -> abcReport(scope, page);
            case SERVICE_FEES -> serviceFeesReport(scope);
        };
    }

    private ReportTable marginReport(ReportScope scope, PageRequest page) {
        List<List<String>> rows = items.marginByProduct(scope.tenantId(), scope.storeId(), scope.from(), scope.to(), page)
                .stream()
                .map(row -> {
                    BigDecimal revenue = (BigDecimal) row[1];
                    BigDecimal cogs = (BigDecimal) row[3];
                    BigDecimal margin = revenue.subtract(cogs);
                    String pct = revenue.signum() == 0 ? "0.00"
                            : margin.multiply(BigDecimal.valueOf(100))
                                    .divide(revenue, 2, java.math.RoundingMode.HALF_UP).toPlainString();
                    return List.of(String.valueOf(row[0]), money(revenue), qty((BigDecimal) row[2]), money(cogs),
                            money(margin), pct + "%");
                })
                .toList();
        return table(ReportKind.MARGIN, scope,
                List.of("Produto", "Receita", "Qtd", "Custo est.", "Margem", "%"), rows);
    }

    private ReportTable abcReport(ReportScope scope, PageRequest page) {
        List<Object[]> raw = items.marginByProduct(scope.tenantId(), scope.storeId(), scope.from(), scope.to(), page);
        BigDecimal total = raw.stream()
                .map(row -> (BigDecimal) row[1])
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        BigDecimal cumulative = BigDecimal.ZERO;
        List<List<String>> rows = new ArrayList<>();
        for (Object[] row : raw) {
            BigDecimal revenue = (BigDecimal) row[1];
            BigDecimal cogs = (BigDecimal) row[3];
            BigDecimal margin = revenue.subtract(cogs);
            cumulative = cumulative.add(revenue);
            String abc;
            if (total.signum() == 0) {
                abc = "C";
            } else {
                BigDecimal share = cumulative.multiply(BigDecimal.valueOf(100))
                        .divide(total, 2, java.math.RoundingMode.HALF_UP);
                if (share.compareTo(new BigDecimal("80.00")) <= 0) {
                    abc = "A";
                } else if (share.compareTo(new BigDecimal("95.00")) <= 0) {
                    abc = "B";
                } else {
                    abc = "C";
                }
            }
            rows.add(List.of(String.valueOf(row[0]), money(revenue), money(cogs), money(margin), abc));
        }
        return table(ReportKind.ABC, scope, List.of("Produto", "Receita", "Custo est.", "Margem", "Classe"), rows);
    }

    private ReportTable salesReport(ReportScope scope, PageRequest page) {
        List<List<String>> rows = sales.listInPeriod(scope.tenantId(), scope.storeId(), scope.from(), scope.to(), page)
                .stream()
                .map(sale -> List.of(sale.getNumber(), sale.getStatus().name(), money(sale.getTotal()),
                        String.valueOf(sale.getOperatorId()), String.valueOf(sale.getCreatedAt())))
                .toList();
        return table(ReportKind.SALES, scope, List.of("Número", "Status", "Total", "Operador", "Data"), rows);
    }

    private ReportTable productsReport(ReportScope scope, PageRequest page) {
        List<List<String>> rows = items.soldByProduct(scope.tenantId(), scope.storeId(), scope.from(), scope.to(), page)
                .stream()
                .map(row -> List.of(String.valueOf(row[0]), money((BigDecimal) row[1]), String.valueOf(row[2])))
                .toList();
        return table(ReportKind.PRODUCTS, scope, List.of("Produto", "Faturamento", "Itens"), rows);
    }

    private ReportTable stockReport(ReportScope scope, PageRequest page) {
        List<List<String>> rows = balances.listForReport(scope.tenantId(), scope.storeId(), page).stream()
                .map(row -> List.of(String.valueOf(row.getVariantId()), qty(row.getQuantity()),
                        money(row.getAvgCost()), money(row.getQuantity().multiply(row.getAvgCost()))))
                .toList();
        return table(ReportKind.STOCK, scope, List.of("Variação", "Quantidade", "Custo médio", "Valor"), rows);
    }

    private ReportTable cashReport(ReportScope scope, PageRequest page) {
        List<List<String>> rows = sessions.listInPeriod(scope.tenantId(), scope.storeId(), scope.from(), scope.to(), page)
                .stream()
                .map(session -> List.of(String.valueOf(session.getId()), session.getStatus().name(),
                        money(session.getOpeningFund()), money(session.getExpectedCash()),
                        session.getCountedCash() == null ? "" : money(session.getCountedCash()),
                        String.valueOf(session.getOpenedAt())))
                .toList();
        return table(ReportKind.CASH, scope, List.of("Sessão", "Status", "Fundo", "Esperado", "Contado", "Abertura"),
                rows);
    }

    private ReportTable financeReport(ReportScope scope, PageRequest page) {
        List<List<String>> rows = new ArrayList<>();
        receivables.listInPeriod(scope.tenantId(), scope.storeId(), scope.from(), scope.to(), page)
                .forEach(row -> rows.add(List.of("RECEBER", row.getDescription(), money(row.getAmount()),
                        row.getStatus().name(), String.valueOf(row.getDueDate()))));
        payables.listInPeriod(scope.tenantId(), scope.storeId(), scope.from(), scope.to(), page)
                .forEach(row -> rows.add(List.of("PAGAR", row.getDescription(), money(row.getAmount()),
                        row.getStatus().name(), String.valueOf(row.getDueDate()))));
        return table(ReportKind.FINANCE, scope, List.of("Tipo", "Descrição", "Valor", "Status", "Vencimento"), rows);
    }

    private ReportTable deliveryReport(ReportScope scope, PageRequest page) {
        List<List<String>> rows = deliveries.listInPeriod(scope.tenantId(), scope.storeId(), scope.from(), scope.to(),
                        page)
                .stream()
                .map(order -> List.of(order.getNumber(), order.getTrackingCode(), order.getStatus().name(),
                        String.valueOf(order.getCreatedAt())))
                .toList();
        return table(ReportKind.DELIVERY, scope, List.of("Número", "Rastreio", "Status", "Data"), rows);
    }

    private ReportTable commissionsReport(ReportScope scope, PageRequest page) {
        List<List<String>> rows = commissions.listInPeriod(scope.tenantId(), scope.storeId(), scope.from(), scope.to(),
                        page)
                .stream()
                .map(row -> List.of(String.valueOf(row.getOperatorId()), money(row.getAmount()), row.getStatus().name(),
                        String.valueOf(row.getSaleId())))
                .toList();
        return table(ReportKind.COMMISSIONS, scope, List.of("Operador", "Valor", "Status", "Venda"), rows);
    }

    /** Taxa de serviço por garçom (quem abriu a comanda); só relatório, sem rateio (D-124). */
    private ReportTable serviceFeesReport(ReportScope scope) {
        List<Object[]> raw = sales.serviceFeesByWaiter(scope.tenantId(), scope.storeId(), scope.from(), scope.to());
        Set<UUID> ids = new HashSet<>();
        raw.forEach(row -> {
            if (row[0] != null) {
                ids.add((UUID) row[0]);
            }
        });
        Map<UUID, String> names = new HashMap<>();
        users.findAllById(ids).forEach(user -> names.put(user.getId(), user.getFullName()));
        List<List<String>> rows = raw.stream()
                .map(row -> List.of(row[0] == null ? "Sem garçom (pedido pelo QR)" : names.getOrDefault((UUID) row[0],
                                String.valueOf(row[0])),
                        String.valueOf(row[1]), money((BigDecimal) row[2]), money((BigDecimal) row[3])))
                .toList();
        return table(ReportKind.SERVICE_FEES, scope,
                List.of("Garçom", "Vendas", "Consumo", "Taxa de serviço"), rows);
    }

    private ReportTable auditReport(ReportScope scope, PageRequest page) {
        List<List<String>> rows = auditLogs.listInPeriod(scope.tenantId(), scope.storeId(), scope.from(), scope.to(),
                        page)
                .stream()
                .map(row -> List.of(row.getAction(), String.valueOf(row.getEntityType()),
                        String.valueOf(row.getActorEmail()), String.valueOf(row.getCreatedAt())))
                .toList();
        return table(ReportKind.AUDIT, scope, List.of("Ação", "Entidade", "Autor", "Data"), rows);
    }

    private static ReportTable table(ReportKind kind, ReportScope scope, List<String> headers, List<List<String>> rows) {
        return new ReportTable(kind, scope.from(), scope.to(), headers, rows);
    }

    private static String money(BigDecimal value) {
        return value == null ? "0.00" : value.setScale(2, java.math.RoundingMode.HALF_UP).toPlainString();
    }

    private static String qty(BigDecimal value) {
        return value == null ? "0.000" : value.setScale(3, java.math.RoundingMode.HALF_UP).toPlainString();
    }
}
