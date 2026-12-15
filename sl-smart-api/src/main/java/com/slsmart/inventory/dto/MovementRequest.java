package com.slsmart.inventory.dto;

import com.slsmart.inventory.domain.StockReason;
import com.slsmart.shared.validation.Money;
import com.slsmart.shared.validation.PositiveQuantity;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.UUID;

public record MovementRequest(
        @NotNull UUID variantId,
        @NotNull StockReason reason,
        @NotNull @PositiveQuantity BigDecimal quantity,
        @Money BigDecimal unitCost,
        @Size(max = 40) String lotCode,
        LocalDate expiryDate,
        UUID lotId,
        @Size(max = 255) String notes) {
}
