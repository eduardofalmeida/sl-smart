package com.slsmart.finance.dto;

import java.math.BigDecimal;
import java.time.Instant;

public record CashFlowResponse(
        Instant from,
        Instant to,
        BigDecimal inflows,
        BigDecimal outflows,
        BigDecimal net) {
}
