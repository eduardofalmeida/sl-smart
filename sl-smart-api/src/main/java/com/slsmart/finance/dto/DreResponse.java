package com.slsmart.finance.dto;

import java.math.BigDecimal;
import java.time.Instant;

public record DreResponse(
        Instant from,
        Instant to,
        BigDecimal revenue,
        BigDecimal cogs,
        BigDecimal expenses,
        BigDecimal profit,
        BigDecimal commissions) {
}
