package com.slsmart.reports.service;

import com.slsmart.cash.repository.CashSessionRepository;
import com.slsmart.delivery.repository.DeliveryOrderRepository;
import com.slsmart.dining.repository.DiningTableRepository;
import com.slsmart.dining.repository.TabRepository;
import com.slsmart.finance.repository.AccountPayableRepository;
import com.slsmart.finance.repository.AccountReceivableRepository;
import com.slsmart.finance.service.FinanceQueryService;
import com.slsmart.identity.domain.AppUser;
import com.slsmart.identity.repository.AppUserRepository;
import com.slsmart.inventory.repository.StockBalanceRepository;
import com.slsmart.inventory.repository.StockMovementRepository;
import com.slsmart.reports.dto.DashboardResponse;
import com.slsmart.reports.repository.SaleItemReportRepository;
import com.slsmart.sales.repository.PaymentRepository;
import com.slsmart.sales.repository.SaleRepository;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class DashboardService {

    private final SaleRepository sales;
    private final PaymentRepository payments;
    private final SaleItemReportRepository items;
    private final StockBalanceRepository balances;
    private final StockMovementRepository movements;
    private final AccountReceivableRepository receivables;
    private final AccountPayableRepository payables;
    private final FinanceQueryService finance;
    private final DiningTableRepository tables;
    private final TabRepository tabs;
    private final DeliveryOrderRepository deliveries;
    private final CashSessionRepository sessions;
    private final AppUserRepository users;

    @SuppressWarnings("java:S107")
    public DashboardService(SaleRepository sales, PaymentRepository payments, SaleItemReportRepository items,
                            StockBalanceRepository balances, StockMovementRepository movements,
                            AccountReceivableRepository receivables, AccountPayableRepository payables,
                            FinanceQueryService finance, DiningTableRepository tables, TabRepository tabs,
                            DeliveryOrderRepository deliveries, CashSessionRepository sessions, AppUserRepository users) {
        this.sales = sales;
        this.payments = payments;
        this.items = items;
        this.balances = balances;
        this.movements = movements;
        this.receivables = receivables;
        this.payables = payables;
        this.finance = finance;
        this.tables = tables;
        this.tabs = tabs;
        this.deliveries = deliveries;
        this.sessions = sessions;
        this.users = users;
    }

    @Transactional(readOnly = true)
    public DashboardResponse dashboard(Instant from, Instant to, boolean allStores) {
        ReportScope scope = ReportScope.of(from, to, allStores);
        UUID tenantId = scope.tenantId();
        UUID storeId = scope.storeId();
        BigDecimal revenue = zero(sales.completedTotal(tenantId, storeId, scope.from(), scope.to()));
        long count = sales.completedCount(tenantId, storeId, scope.from(), scope.to());
        BigDecimal ticket = count == 0 ? BigDecimal.ZERO.setScale(2)
                : revenue.divide(BigDecimal.valueOf(count), 2, RoundingMode.HALF_UP);
        var dre = finance.dre(scope.from(), scope.to(), allStores);
        var flow = finance.cashFlow(scope.from(), scope.to(), allStores);
        BigDecimal openAr = zero(receivables.openRemaining(tenantId, storeId));
        BigDecimal openAp = zero(payables.openRemaining(tenantId, storeId));
        return new DashboardResponse(scope.from(), scope.to(),
                new DashboardResponse.Sales(revenue, count, ticket,
                        named(payments.confirmedByKind(tenantId, storeId, scope.from(), scope.to())),
                        named(sales.completedByChannel(tenantId, storeId, scope.from(), scope.to())),
                        hours(sales.completedByHour(tenantId, storeId, scope.from(), scope.to()))),
                named(items.soldByProduct(tenantId, storeId, scope.from(), scope.to(), PageRequest.of(0, 10))),
                new DashboardResponse.Stock(balances.countLowStock(tenantId, storeId),
                        balances.countStockouts(tenantId, storeId),
                        zero(balances.inventoryValue(tenantId, storeId)),
                        zero(movements.lossesBetween(tenantId, storeId, scope.from(), scope.to()))),
                new DashboardResponse.Finance(openAr, openAp, flow.net().add(openAr).subtract(openAp), dre.profit()),
                new DashboardResponse.Operations(tables.countOccupied(tenantId, storeId),
                        tabs.countOpen(tenantId, storeId), deliveries.countOpen(tenantId, storeId),
                        sessions.countOpen(tenantId, storeId)),
                team(sales.operatorStats(tenantId, storeId, scope.from(), scope.to())));
    }

    private static List<DashboardResponse.NamedAmount> named(List<Object[]> rows) {
        return rows.stream().map(row -> new DashboardResponse.NamedAmount(String.valueOf(row[0]),
                zero((BigDecimal) row[1]), ((Number) row[2]).longValue())).toList();
    }

    private static List<DashboardResponse.HourAmount> hours(List<Object[]> rows) {
        return rows.stream().map(row -> new DashboardResponse.HourAmount(((Number) row[0]).intValue(),
                zero((BigDecimal) row[1]), ((Number) row[2]).longValue())).toList();
    }

    private List<DashboardResponse.OperatorRow> team(List<Object[]> rows) {
        List<UUID> ids = rows.stream().map(row -> (UUID) row[0]).toList();
        Map<UUID, String> names = ids.isEmpty() ? Map.of() : users.findAllById(ids).stream()
                .collect(Collectors.toMap(AppUser::getId, AppUser::getFullName, (left, right) -> left));
        return rows.stream().map(row -> {
            UUID id = (UUID) row[0];
            return new DashboardResponse.OperatorRow(id.toString(), names.getOrDefault(id, ""),
                    zero((BigDecimal) row[1]), ((Number) row[2]).longValue(), zero((BigDecimal) row[3]));
        }).toList();
    }

    private static BigDecimal zero(BigDecimal value) {
        return value == null ? BigDecimal.ZERO.setScale(2) : value;
    }
}
