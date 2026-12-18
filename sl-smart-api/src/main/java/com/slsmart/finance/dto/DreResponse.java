package com.slsmart.finance.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import java.math.BigDecimal;
import java.time.Instant;

public record DreResponse(
        Instant from,
        Instant to,
        BigDecimal revenue,
        BigDecimal cogs,
        BigDecimal expenses,
        BigDecimal profit,
        BigDecimal commissions,
        @Schema(description = "Taxa de serviço das comandas, já incluída em revenue (D-124).") BigDecimal serviceFees) {
}
