package com.slsmart.inventory.dto;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.UUID;

public record ExpiringLotResponse(
        UUID lotId,
        UUID variantId,
        String displayName,
        String lotCode,
        LocalDate expiryDate,
        BigDecimal quantity,
        boolean expired) {
}
