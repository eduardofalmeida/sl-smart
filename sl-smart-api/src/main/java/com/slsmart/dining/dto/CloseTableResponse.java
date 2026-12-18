package com.slsmart.dining.dto;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

/** Resultado do fechamento da mesa: cada comanda fechada traz a própria venda (D-125). */
public record CloseTableResponse(
        UUID tableId,
        List<TabResponse> tabs,
        BigDecimal total,
        BigDecimal changeAmount) {
}
