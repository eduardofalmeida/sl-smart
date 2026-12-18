package com.slsmart.finance.service;

import com.slsmart.customers.service.CustomerService;
import com.slsmart.delivery.domain.StoreSettings;
import com.slsmart.delivery.repository.StoreSettingsRepository;
import com.slsmart.finance.domain.CategoryKind;
import com.slsmart.finance.dto.CashFlowResponse;
import com.slsmart.finance.dto.CommissionSettingsRequest;
import com.slsmart.finance.dto.CommissionSettingsResponse;
import com.slsmart.finance.dto.DreResponse;
import com.slsmart.finance.dto.FinanceReadingResponse;
import com.slsmart.finance.dto.FinanceReadingResponse.Bucket;
import com.slsmart.finance.dto.FinanceReadingResponse.CategoryAmount;
import com.slsmart.finance.dto.FinanceReadingResponse.Flow;
import com.slsmart.finance.dto.FinanceReadingResponse.Movement;
import com.slsmart.finance.dto.FinanceReadingResponse.PartyBalance;
import com.slsmart.finance.dto.FinanceReadingResponse.Position;
import com.slsmart.finance.repository.AccountPayableRepository;
import com.slsmart.finance.repository.AccountReceivableRepository;
import com.slsmart.finance.repository.CommissionRepository;
import com.slsmart.identity.domain.AppUser;
import com.slsmart.identity.repository.AppUserRepository;
import com.slsmart.sales.service.SalesCustomerQuery;
import com.slsmart.shared.exception.BusinessRuleException;
import com.slsmart.shared.tenant.StoreContext;
import com.slsmart.shared.tenant.TenantContext;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class FinanceQueryService {

    static final int MOVEMENT_LIMIT = 80;

    private static final List<String> BUCKETS = List.of("OVERDUE", "DUE_7", "DUE_30", "LATER");

    private final SalesCustomerQuery sales;
    private final AccountReceivableRepository receivables;
    private final AccountPayableRepository payables;
    private final CommissionRepository commissions;
    private final StoreSettingsRepository settings;
    private final CustomerService customers;
    private final AppUserRepository users;
    private final Clock clock;

    public FinanceQueryService(SalesCustomerQuery sales, AccountReceivableRepository receivables,
                               AccountPayableRepository payables, CommissionRepository commissions,
                               StoreSettingsRepository settings, CustomerService customers,
                               AppUserRepository users, Clock clock) {
        this.sales = sales;
        this.receivables = receivables;
        this.payables = payables;
        this.commissions = commissions;
        this.settings = settings;
        this.customers = customers;
        this.users = users;
        this.clock = clock;
    }

    @Transactional(readOnly = true)
    public CashFlowResponse cashFlow(Instant from, Instant to, boolean allStores) {
        Period period = period(from, to);
        Flow flow = flow(period, storeId(allStores));
        return new CashFlowResponse(period.from(), period.to(), flow.inflows(), flow.outflows(), flow.net());
    }

    @Transactional(readOnly = true)
    public DreResponse dre(Instant from, Instant to, boolean allStores) {
        return dre(period(from, to), storeId(allStores));
    }

    @Transactional(readOnly = true)
    public FinanceReadingResponse reading(Instant from, Instant to, boolean allStores) {
        Period period = period(from, to);
        UUID tenantId = TenantContext.requireTenantId();
        UUID storeId = storeId(allStores);
        DreResponse dre = dre(period, storeId);
        Flow flow = flow(period, storeId);
        MovementPage movements = movements(tenantId, storeId, period);
        return new FinanceReadingResponse(position(tenantId, storeId), dre, flow,
                categories(tenantId, storeId, period), openByCustomer(tenantId, storeId), movements.rows(),
                movements.truncated());
    }

    @Transactional(readOnly = true)
    public CommissionSettingsResponse settings() {
        return new CommissionSettingsResponse(loadSettings().getCommissionPercent());
    }

    @Transactional
    public CommissionSettingsResponse updateSettings(CommissionSettingsRequest request) {
        StoreSettings row = loadSettings();
        row.setCommissionPercent(request.commissionPercent());
        settings.saveAndFlush(row);
        return new CommissionSettingsResponse(row.getCommissionPercent());
    }

    private DreResponse dre(Period period, UUID storeId) {
        UUID tenantId = TenantContext.requireTenantId();
        BigDecimal revenue = zero(sales.completedTotal(tenantId, storeId, period.from(), period.to()));
        BigDecimal cogs = zero(payables.settledBetween(tenantId, storeId, period.from(), period.to(), CategoryKind.COGS));
        BigDecimal commissionsSettled = zero(commissions.settledBetween(tenantId, storeId, period.from(), period.to()));
        BigDecimal expenses = zero(payables.settledBetween(tenantId, storeId, period.from(), period.to(),
                CategoryKind.EXPENSE)).add(commissionsSettled);
        BigDecimal serviceFees = zero(sales.completedServiceFees(tenantId, storeId, period.from(), period.to()));
        return new DreResponse(period.from(), period.to(), revenue, cogs, expenses,
                revenue.subtract(cogs).subtract(expenses), commissionsSettled, serviceFees);
    }

    private Flow flow(Period period, UUID storeId) {
        UUID tenantId = TenantContext.requireTenantId();
        BigDecimal saleInflows = zero(sales.confirmedInflows(tenantId, storeId, period.from(), period.to()));
        BigDecimal receivableInflows = zero(receivables.settledBetween(tenantId, storeId, period.from(), period.to()));
        BigDecimal payableOutflows = zero(payables.settledBetween(tenantId, storeId, period.from(), period.to(), null));
        BigDecimal commissionOutflows = zero(commissions.settledBetween(tenantId, storeId, period.from(), period.to()));
        BigDecimal inflows = saleInflows.add(receivableInflows);
        BigDecimal outflows = payableOutflows.add(commissionOutflows);
        return new Flow(saleInflows, receivableInflows, payableOutflows, commissionOutflows, inflows, outflows,
                inflows.subtract(outflows));
    }

    private Position position(UUID tenantId, UUID storeId) {
        LocalDate today = LocalDate.now(clock.withZone(ZoneOffset.UTC));
        List<Bucket> receivableAging = buckets(receivables.openAmountsByDueDate(tenantId, storeId), today);
        List<Bucket> payableAging = buckets(payables.openAmountsByDueDate(tenantId, storeId), today);
        return new Position(sum(receivableAging), sum(payableAging), amount(receivableAging, "OVERDUE"),
                amount(payableAging, "OVERDUE"), receivableAging, payableAging);
    }

    private List<CategoryAmount> categories(UUID tenantId, UUID storeId, Period period) {
        return payables.settledByCategory(tenantId, storeId, period.from(), period.to()).stream()
                .map(row -> new CategoryAmount(String.valueOf(row[0]), String.valueOf(row[1]), zero((BigDecimal) row[2])))
                .toList();
    }

    private List<PartyBalance> openByCustomer(UUID tenantId, UUID storeId) {
        List<Object[]> rows = receivables.openByCustomer(tenantId, storeId, PageRequest.of(0, 8));
        Map<UUID, String> names = customers.names(rows.stream().map(row -> (UUID) row[0]).toList());
        return rows.stream()
                .map(row -> new PartyBalance((UUID) row[0], names.get((UUID) row[0]), zero((BigDecimal) row[1])))
                .toList();
    }

    private MovementPage movements(UUID tenantId, UUID storeId, Period period) {
        PageRequest page = PageRequest.of(0, MOVEMENT_LIMIT);
        List<Movement> rows = new ArrayList<>();
        var saleLines = sales.confirmedInflowLines(tenantId, storeId, period.from(), period.to(), MOVEMENT_LIMIT);
        saleLines.forEach(line -> rows.add(new Movement(line.occurredAt(), "IN", "SALE_PAYMENT",
                saleLabel(line.saleNumber(), line.kind()), zero(line.amount()))));
        var receivableLines = receivables.settledLines(tenantId, storeId, period.from(), period.to(), page);
        receivableLines.forEach(row -> rows.add(new Movement((Instant) row[0], "IN", "RECEIVABLE",
                String.valueOf(row[1]), zero((BigDecimal) row[2]))));
        var payableLines = payables.settledLines(tenantId, storeId, period.from(), period.to(), page);
        payableLines.forEach(row -> rows.add(new Movement((Instant) row[0], "OUT", "PAYABLE",
                String.valueOf(row[1]), zero((BigDecimal) row[2]))));
        List<Object[]> commissionRows = commissions.settledLines(tenantId, storeId, period.from(), period.to(), page);
        Map<UUID, String> operators = operatorNames(commissionRows.stream().map(row -> (UUID) row[1]).toList());
        commissionRows.forEach(row -> {
            String operator = operators.get((UUID) row[1]);
            String description = operator == null || operator.isBlank() ? "Comissão" : "Comissão · " + operator;
            rows.add(new Movement((Instant) row[0], "OUT", "COMMISSION", description, zero((BigDecimal) row[2])));
        });
        rows.sort(Comparator.comparing(Movement::occurredAt, Comparator.nullsLast(Comparator.reverseOrder())));
        boolean truncated = saleLines.size() == MOVEMENT_LIMIT || receivableLines.size() == MOVEMENT_LIMIT
                || payableLines.size() == MOVEMENT_LIMIT || commissionRows.size() == MOVEMENT_LIMIT
                || rows.size() > MOVEMENT_LIMIT;
        if (rows.size() > MOVEMENT_LIMIT) {
            return new MovementPage(rows.subList(0, MOVEMENT_LIMIT), true);
        }
        return new MovementPage(rows, truncated);
    }

    private Map<UUID, String> operatorNames(List<UUID> ids) {
        List<UUID> present = ids.stream().filter(id -> id != null).distinct().toList();
        if (present.isEmpty()) {
            return Map.of();
        }
        UUID tenantId = TenantContext.requireTenantId();
        Map<UUID, String> names = new LinkedHashMap<>();
        for (AppUser user : users.findAllById(present)) {
            if (tenantId.equals(user.getTenantId())) {
                names.put(user.getId(), user.getFullName());
            }
        }
        return names;
    }

    private static String saleLabel(String number, String kind) {
        String sale = number == null || number.isBlank() ? "Venda" : "Venda " + number;
        return kind == null || kind.isBlank() ? sale : sale + " · " + kind;
    }

    private static List<Bucket> buckets(List<Object[]> rows, LocalDate today) {
        LocalDate weekEnd = today.plusDays(7);
        LocalDate monthEnd = today.plusDays(30);
        Map<String, BigDecimal> amounts = new LinkedHashMap<>();
        Map<String, Long> counts = new LinkedHashMap<>();
        for (String key : BUCKETS) {
            amounts.put(key, BigDecimal.ZERO.setScale(2));
            counts.put(key, 0L);
        }
        for (Object[] row : rows) {
            LocalDate due = (LocalDate) row[0];
            String key;
            if (due.isBefore(today)) {
                key = "OVERDUE";
            } else if (!due.isAfter(weekEnd)) {
                key = "DUE_7";
            } else if (!due.isAfter(monthEnd)) {
                key = "DUE_30";
            } else {
                key = "LATER";
            }
            amounts.put(key, amounts.get(key).add(zero((BigDecimal) row[1])));
            counts.put(key, counts.get(key) + ((Number) row[2]).longValue());
        }
        return BUCKETS.stream().map(key -> new Bucket(key, amounts.get(key), counts.get(key))).toList();
    }

    private static BigDecimal sum(List<Bucket> buckets) {
        return buckets.stream().map(Bucket::amount).reduce(BigDecimal.ZERO.setScale(2), BigDecimal::add);
    }

    private static BigDecimal amount(List<Bucket> buckets, String key) {
        return buckets.stream().filter(bucket -> key.equals(bucket.key())).map(Bucket::amount).findFirst()
                .orElse(BigDecimal.ZERO.setScale(2));
    }

    private StoreSettings loadSettings() {
        UUID storeId = StoreContext.requireStoreId();
        return settings.findByStoreId(storeId).orElseGet(() ->
                settings.saveAndFlush(new StoreSettings(TenantContext.requireTenantId(), storeId)));
    }

    private static UUID storeId(boolean allStores) {
        return allStores ? null : StoreContext.requireStoreId();
    }

    private static Period period(Instant from, Instant to) {
        if (from == null || to == null || !from.isBefore(to)) {
            throw new BusinessRuleException("Informe um período válido (início anterior ao fim).");
        }
        return new Period(from, to);
    }

    private static BigDecimal zero(BigDecimal value) {
        return value == null ? BigDecimal.ZERO.setScale(2) : value;
    }

    private record Period(Instant from, Instant to) {
    }

    private record MovementPage(List<Movement> rows, boolean truncated) {
    }
}
