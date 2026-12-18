package com.slsmart.dining.dto;

import com.slsmart.dining.domain.TableStatus;
import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

/** Comandas abertas da mesa e o total da mesa, para a pré-conta e o fechamento conjunto (D-125). */
public record TableTabsResponse(
        UUID tableId,
        String tableName,
        TableStatus status,
        List<TabResponse> tabs,
        BigDecimal subtotal,
        BigDecimal serviceFee,
        BigDecimal total) {
}
