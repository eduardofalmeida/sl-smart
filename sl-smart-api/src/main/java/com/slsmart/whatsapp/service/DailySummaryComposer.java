package com.slsmart.whatsapp.service;

import com.slsmart.cash.service.CashDayQuery;
import com.slsmart.cash.service.CashDayQuery.DaySession;
import com.slsmart.experience.dto.ReplenishmentItem;
import com.slsmart.experience.service.InsightService;
import com.slsmart.reports.dto.DashboardResponse;
import com.slsmart.reports.service.DashboardService;
import com.slsmart.whatsapp.domain.DailySummaryModel;
import java.math.BigDecimal;
import java.text.NumberFormat;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.stream.Collectors;
import org.springframework.stereotype.Component;

/**
 * Monta o texto de cada modelo do resumo do dia com as mesmas consultas do painel e da reposição (D-128).
 * O dia de operação começa na abertura do primeiro caixa da data e termina no fechamento do último,
 * o que cobre o bar que fecha depois da meia-noite.
 */
@Component
public class DailySummaryComposer {

    static final int MAX_LIST = 8;
    private static final Locale PT_BR = Locale.of("pt", "BR");
    private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("dd/MM/yyyy");
    private static final Map<String, String> PAYMENTS = Map.of("CASH", "Dinheiro", "PIX", "Pix",
            "DEBIT", "Débito", "CREDIT", "Crédito", "MEAL_VOUCHER", "Vale-refeição", "STORE_CREDIT", "Fiado");
    private static final Map<String, String> CHANNELS = Map.of("PDV", "Balcão", "SALAO", "Salão",
            "DELIVERY", "Delivery");

    private final DashboardService dashboard;
    private final InsightService insights;
    private final CashDayQuery cash;
    private final Clock clock;

    public DailySummaryComposer(DashboardService dashboard, InsightService insights, CashDayQuery cash,
                                Clock clock) {
        this.dashboard = dashboard;
        this.insights = insights;
        this.cash = cash;
        this.clock = clock;
    }

    public record Period(LocalDate date, Instant from, Instant to, List<DaySession> sessions) {
    }

    /** Período do dia de operação na loja do contexto. */
    public Period period(LocalDate date, ZoneId zone) {
        Instant dayStart = date.atStartOfDay(zone).toInstant();
        Instant dayEnd = date.plusDays(1).atStartOfDay(zone).toInstant();
        Instant now = clock.instant();
        List<DaySession> day = cash.openedBetween(dayStart, dayEnd);
        Instant from = day.stream().map(DaySession::openedAt).min(Comparator.naturalOrder()).orElse(dayStart);
        Instant to;
        if (day.isEmpty()) {
            to = dayEnd.isBefore(now) ? dayEnd : now;
        } else if (day.stream().anyMatch(DaySession::open)) {
            to = now;
        } else {
            to = day.stream().map(DaySession::closedAt).filter(Objects::nonNull).max(Comparator.naturalOrder())
                    .orElse(now);
        }
        if (!from.isBefore(to)) {
            to = from.plusSeconds(1);
        }
        return new Period(date, from, to, day);
    }

    public Map<DailySummaryModel, String> compose(Period period) {
        DashboardResponse data = dashboard.dashboard(period.from(), period.to(), false);
        Map<DailySummaryModel, String> texts = new EnumMap<>(DailySummaryModel.class);
        texts.put(DailySummaryModel.FINANCIAL, financial(data, period.sessions()));
        texts.put(DailySummaryModel.STOCK, stock(data, insights.replenishment()));
        texts.put(DailySummaryModel.OPERATIONS, operations(data));
        return texts;
    }

    static String date(LocalDate date) {
        return DATE.format(date);
    }

    static String financial(DashboardResponse data, List<DaySession> day) {
        StringBuilder text = new StringBuilder();
        text.append("Faturamento: ").append(money(data.sales().revenue())).append(" em ").append(data.sales().count())
                .append(data.sales().count() == 1 ? " venda" : " vendas")
                .append(" (ticket médio ").append(money(data.sales().averageTicket())).append(")");
        if (!data.sales().byPayment().isEmpty()) {
            text.append("\nPor forma de pagamento: ").append(data.sales().byPayment().stream()
                    .map(row -> PAYMENTS.getOrDefault(row.name(), row.name()) + " " + money(row.amount()))
                    .collect(Collectors.joining(", ")));
        }
        BigDecimal discounts = data.team().stream().map(DashboardResponse.OperatorRow::discounts)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        if (discounts.signum() > 0) {
            text.append("\nDescontos: ").append(money(discounts));
        }
        List<DaySession> closed = day.stream().filter(session -> !session.open()).toList();
        BigDecimal difference = closed.stream().map(DaySession::difference).filter(Objects::nonNull)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        text.append("\nCaixas fechados: ").append(closed.size());
        if (difference.signum() != 0) {
            text.append(" (diferença ").append(difference.signum() > 0 ? "+" : "").append(money(difference))
                    .append(")");
        }
        text.append("\nLucro estimado: ").append(money(data.finance().estimatedProfit()));
        return text.toString();
    }

    static String stock(DashboardResponse data, List<ReplenishmentItem> replenishment) {
        StringBuilder text = new StringBuilder();
        text.append("Abaixo do mínimo: ").append(data.stock().lowStock())
                .append(" · Zerados: ").append(data.stock().stockouts());
        if (data.stock().losses().signum() > 0) {
            text.append("\nPerdas no dia: ").append(money(data.stock().losses()));
        }
        if (!replenishment.isEmpty()) {
            text.append("\nRepor: ").append(replenishment.stream().limit(MAX_LIST)
                    .map(item -> name(item) + " (" + quantity(item.quantity()) + " de mín. " + quantity(item.minStock())
                            + ")")
                    .collect(Collectors.joining("; ")));
            if (replenishment.size() > MAX_LIST) {
                text.append(" e mais ").append(replenishment.size() - MAX_LIST);
            }
        } else {
            text.append("\nNenhum item para repor.");
        }
        text.append("\nValor em estoque: ").append(money(data.stock().inventoryValue()));
        return text.toString();
    }

    static String operations(DashboardResponse data) {
        StringBuilder text = new StringBuilder();
        if (data.topProducts().isEmpty()) {
            text.append("Nenhum item vendido.");
        } else {
            text.append("Mais vendidos: ").append(data.topProducts().stream().limit(5)
                    .map(row -> row.name() + " " + money(row.amount())).collect(Collectors.joining(", ")));
        }
        if (!data.sales().byChannel().isEmpty()) {
            text.append("\nPor canal: ").append(data.sales().byChannel().stream()
                    .map(row -> CHANNELS.getOrDefault(row.name(), row.name()) + " " + money(row.amount()))
                    .collect(Collectors.joining(", ")));
        }
        long cancellations = data.team().stream().mapToLong(DashboardResponse.OperatorRow::cancellations).sum();
        text.append("\nCancelamentos: ").append(cancellations);
        data.sales().byHour().stream().max(Comparator.comparing(DashboardResponse.HourAmount::amount))
                .ifPresent(hour -> text.append("\nHorário de pico: ").append(hour.hour()).append("h"));
        var open = data.operations();
        if (open.openTabs() + open.openDeliveries() + open.openCashSessions() > 0) {
            text.append("\nAinda abertos: ").append(open.openTabs()).append(" comanda(s), ")
                    .append(open.openDeliveries()).append(" delivery(s), ").append(open.openCashSessions())
                    .append(" caixa(s)");
        }
        return text.toString();
    }

    private static String name(ReplenishmentItem item) {
        return item.variantName() == null || item.variantName().isBlank()
                ? item.productName() : item.productName() + " " + item.variantName();
    }

    static String money(BigDecimal value) {
        return NumberFormat.getCurrencyInstance(PT_BR).format(value == null ? BigDecimal.ZERO : value)
                .replace(' ', ' ');
    }

    private static String quantity(BigDecimal value) {
        return value == null ? "0" : value.stripTrailingZeros().toPlainString().replace('.', ',');
    }
}
