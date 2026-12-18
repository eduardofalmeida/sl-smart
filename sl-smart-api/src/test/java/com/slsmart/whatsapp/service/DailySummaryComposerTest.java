package com.slsmart.whatsapp.service;

import static org.assertj.core.api.Assertions.assertThat;

import com.slsmart.experience.dto.ReplenishmentItem;
import com.slsmart.reports.dto.DashboardResponse;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import java.util.stream.IntStream;
import org.junit.jupiter.api.Test;

class DailySummaryComposerTest {

    private static DashboardResponse dashboard(BigDecimal revenue, long count, List<DashboardResponse.NamedAmount> top,
                                               long openTabs) {
        return new DashboardResponse(Instant.EPOCH, Instant.EPOCH.plusSeconds(60),
                new DashboardResponse.Sales(revenue, count, new BigDecimal("15.00"),
                        List.of(new DashboardResponse.NamedAmount("PIX", revenue, count)),
                        List.of(new DashboardResponse.NamedAmount("SALAO", revenue, count)),
                        List.of(new DashboardResponse.HourAmount(21, revenue, count))),
                top,
                new DashboardResponse.Stock(12, 2, new BigDecimal("1500.00"), new BigDecimal("8.50")),
                new DashboardResponse.Finance(BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO, new BigDecimal("40.00")),
                new DashboardResponse.Operations(1, openTabs, 0, 0),
                List.of(new DashboardResponse.OperatorRow("x", "Ana", revenue, 3, new BigDecimal("5.00"))));
    }

    @Test
    void financialShowsPaymentsDiscountsAndProfit() {
        String text = DailySummaryComposer.financial(dashboard(new BigDecimal("1234.50"), 82, List.of(), 0), List.of());
        assertThat(text).contains("Faturamento: R$ 1.234,50 em 82 vendas (ticket médio R$ 15,00)")
                .contains("Pix R$ 1.234,50").contains("Descontos: R$ 5,00").contains("Caixas fechados: 0")
                .contains("Lucro estimado: R$ 40,00");
    }

    @Test
    void stockListsAtMostEightItemsAndLosses() {
        List<ReplenishmentItem> items = IntStream.range(0, 10).mapToObj(i -> new ReplenishmentItem(UUID.randomUUID(),
                "Item " + i, i == 0 ? "600ml" : null, new BigDecimal("1.500"), new BigDecimal("4"), BigDecimal.TEN,
                null, null, null, null, null, null, null)).toList();
        String text = DailySummaryComposer.stock(dashboard(BigDecimal.TEN, 1, List.of(), 0), items);
        assertThat(text).contains("Abaixo do mínimo: 12 · Zerados: 2").contains("Perdas no dia: R$ 8,50")
                .contains("Item 0 600ml (1,5 de mín. 4)").contains("e mais 2").doesNotContain("Item 9");
        assertThat(DailySummaryComposer.stock(dashboard(BigDecimal.TEN, 1, List.of(), 0), List.of()))
                .contains("Nenhum item para repor.");
    }

    @Test
    void operationsShowsTopChannelsPeakAndWhatIsStillOpen() {
        String text = DailySummaryComposer.operations(dashboard(new BigDecimal("90.00"), 3,
                List.of(new DashboardResponse.NamedAmount("Chopp", new BigDecimal("60.00"), 4)), 2));
        assertThat(text).contains("Mais vendidos: Chopp R$ 60,00").contains("Por canal: Salão R$ 90,00")
                .contains("Cancelamentos: 3").contains("Horário de pico: 21h").contains("Ainda abertos: 2 comanda(s)");
        assertThat(DailySummaryComposer.operations(dashboard(BigDecimal.ZERO, 0, List.of(), 0)))
                .startsWith("Nenhum item vendido.").doesNotContain("Ainda abertos");
        assertThat(DailySummaryComposer.date(LocalDate.of(2026, 12, 5))).isEqualTo("05/12/2026");
    }
}
