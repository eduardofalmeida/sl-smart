package com.slsmart.reports.dto;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

public record DashboardResponse(
        Instant from,
        Instant to,
        Sales sales,
        List<NamedAmount> topProducts,
        Stock stock,
        Finance finance,
        Operations operations,
        List<OperatorRow> team) {

    public record Sales(BigDecimal revenue, long count, BigDecimal averageTicket,
                        List<NamedAmount> byPayment, List<NamedAmount> byChannel, List<HourAmount> byHour) {
    }

    public record NamedAmount(String name, BigDecimal amount, long count) {
    }

    public record HourAmount(int hour, BigDecimal amount, long count) {
    }

    public record Stock(long lowStock, long stockouts, BigDecimal inventoryValue, BigDecimal losses) {
    }

    public record Finance(BigDecimal openReceivables, BigDecimal openPayables, BigDecimal projectedBalance,
                          BigDecimal estimatedProfit) {
    }

    public record Operations(long occupiedTables, long openTabs, long openDeliveries, long openCashSessions) {
    }

    public record OperatorRow(String operatorId, String operatorName, BigDecimal sales, long cancellations,
                               BigDecimal discounts) {
    }
}
