package com.slsmart.experience.dto;

import java.math.BigDecimal;
import java.util.UUID;

public record ReplenishmentItem(
        UUID variantId,
        String productName,
        String variantName,
        BigDecimal quantity,
        BigDecimal minStock,
        BigDecimal suggested) {
}
