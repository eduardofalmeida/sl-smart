package com.slsmart.experience.service;

import com.slsmart.delivery.repository.DeliveryOrderRepository;
import com.slsmart.dining.repository.TabRepository;
import com.slsmart.experience.dto.AssistantAnswer;
import com.slsmart.experience.dto.AssistantAskRequest;
import com.slsmart.experience.dto.AssistantQuery;
import com.slsmart.finance.dto.DreResponse;
import com.slsmart.finance.service.FinanceQueryService;
import com.slsmart.reports.dto.ReportKind;
import com.slsmart.reports.dto.ReportTable;
import com.slsmart.reports.service.ReportService;
import com.slsmart.sales.repository.SaleRepository;
import com.slsmart.shared.exception.BusinessRuleException;
import com.slsmart.shared.tenant.StoreAggregationScope;
import com.slsmart.shared.tenant.StoreContext;
import com.slsmart.shared.tenant.TenantContext;
import java.time.Clock;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AssistantService {

    static final List<AssistantQuery> CATALOG = List.of(
            new AssistantQuery("SALES_TODAY", "Vendas de hoje", "Faturamento e quantidade de vendas concluídas no dia."),
            new AssistantQuery("LOW_STOCK", "Estoque baixo", "Itens no mínimo ou sem saldo, com sugestão de reposição."),
            new AssistantQuery("OPEN_TABS", "Comandas abertas", "Quantidade de comandas em aberto na loja."),
            new AssistantQuery("OPEN_DELIVERIES", "Deliveries abertos", "Pedidos de delivery ainda não entregues."),
            new AssistantQuery("TOP_PRODUCTS", "Mais vendidos", "Produtos com maior faturamento no período."),
            new AssistantQuery("DRE", "DRE simplificado", "Receita, CMV, despesas e lucro do período."),
            new AssistantQuery("MARGIN_ABC", "Margem e curva ABC", "Receita, custo estimado, margem e classe ABC."));

    private final SaleRepository sales;
    private final InsightService insights;
    private final TabRepository tabs;
    private final DeliveryOrderRepository deliveries;
    private final com.slsmart.reports.repository.SaleItemReportRepository items;
    private final FinanceQueryService finance;
    private final ReportService reports;
    private final ControlledQueryResolver resolver;
    private final StoreAggregationScope storeAggregation;
    private final Clock clock;

    public AssistantService(SaleRepository sales, InsightService insights, TabRepository tabs,
                            DeliveryOrderRepository deliveries,
                            com.slsmart.reports.repository.SaleItemReportRepository items,
                            FinanceQueryService finance, ReportService reports,
                            ControlledQueryResolver resolver, StoreAggregationScope storeAggregation, Clock clock) {
        this.sales = sales;
        this.insights = insights;
        this.tabs = tabs;
        this.deliveries = deliveries;
        this.items = items;
        this.finance = finance;
        this.reports = reports;
        this.resolver = resolver;
        this.storeAggregation = storeAggregation;
        this.clock = clock;
    }

    public List<AssistantQuery> catalog() {
        return CATALOG;
    }

    @Transactional(readOnly = true)
    public AssistantAnswer ask(AssistantAskRequest request) {
        String resolvedKey = resolver.resolve(request.key(), request.prompt());
        AssistantQuery query = CATALOG.stream().filter(item -> item.key().equals(resolvedKey))
                .findFirst()
                .orElseThrow(() -> new BusinessRuleException("Consulta não cadastrada. Use apenas as chaves pré-definidas."));
        Instant to = request.to() == null ? clock.instant() : request.to();
        Instant from = request.from() == null ? to.minus(1, ChronoUnit.DAYS) : request.from();
        storeAggregation.bind(request.allStores());
        UUID tenantId = TenantContext.requireTenantId();
        UUID storeId = request.allStores() ? null : StoreContext.requireStoreId();
        Map<String, Object> data = switch (query.key()) {
            case "SALES_TODAY" -> Map.of(
                    "revenue", zero(sales.completedTotal(tenantId, storeId, from, to)),
                    "count", sales.completedCount(tenantId, storeId, from, to));
            case "LOW_STOCK" -> Map.of("items", insights.replenishment());
            case "OPEN_TABS" -> Map.of("count", tabs.countOpen(tenantId, storeId));
            case "OPEN_DELIVERIES" -> Map.of("count", deliveries.countOpen(tenantId, storeId));
            case "TOP_PRODUCTS" -> Map.of("items", items.soldByProduct(tenantId, storeId, from, to, PageRequest.of(0, 8))
                    .stream().map(row -> Map.of("name", String.valueOf(row[0]), "amount", row[1], "count", row[2]))
                    .toList());
            case "DRE" -> dre(from, to, request.allStores());
            case "MARGIN_ABC" -> marginAbc(from, to, request.allStores());
            default -> throw new BusinessRuleException("Consulta não cadastrada.");
        };
        return new AssistantAnswer(query.key(), query.title(), data);
    }

    private Map<String, Object> dre(Instant from, Instant to, boolean allStores) {
        DreResponse dre = finance.dre(from, to, allStores);
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("revenue", dre.revenue());
        data.put("cogs", dre.cogs());
        data.put("expenses", dre.expenses());
        data.put("profit", dre.profit());
        return data;
    }

    private Map<String, Object> marginAbc(Instant from, Instant to, boolean allStores) {
        ReportTable table = reports.table(ReportKind.ABC, from, to, allStores);
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("headers", table.headers());
        data.put("rows", table.rows());
        return data;
    }

    private static java.math.BigDecimal zero(java.math.BigDecimal value) {
        return value == null ? java.math.BigDecimal.ZERO : value;
    }
}
