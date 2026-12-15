package com.slsmart.finance.dto;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * Leitura do financeiro. Os totais repetem o DRE e o fluxo já calculados;
 * aging, categorias e movimentos só agrupam essas mesmas parcelas.
 */
public record FinanceReadingResponse(
        Position position,
        DreResponse dre,
        Flow flow,
        List<CategoryAmount> settledByCategory,
        List<PartyBalance> openReceivablesByCustomer,
        List<Movement> movements,
        boolean movementsTruncated) {

    public record Position(
            BigDecimal openReceivables,
            BigDecimal openPayables,
            BigDecimal overdueReceivables,
            BigDecimal overduePayables,
            List<Bucket> receivableAging,
            List<Bucket> payableAging) {
    }

    public record Bucket(String key, BigDecimal amount, long count) {
    }

    public record Flow(
            BigDecimal saleInflows,
            BigDecimal receivableInflows,
            BigDecimal payableOutflows,
            BigDecimal commissionOutflows,
            BigDecimal inflows,
            BigDecimal outflows,
            BigDecimal net) {
    }

    public record CategoryAmount(String name, String kind, BigDecimal amount) {
    }

    public record PartyBalance(UUID id, String name, BigDecimal amount) {
    }

    public record Movement(Instant occurredAt, String direction, String source, String description, BigDecimal amount) {
    }
}
