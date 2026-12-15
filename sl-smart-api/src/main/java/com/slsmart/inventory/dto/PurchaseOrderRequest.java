package com.slsmart.inventory.dto;

import com.slsmart.shared.validation.Money;
import com.slsmart.shared.validation.PositiveQuantity;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

public record PurchaseOrderRequest(
        @NotNull UUID supplierId,
        LocalDate expectedDate,
        @Size(max = 255) String notes,
        @NotEmpty @Valid List<Item> items,
        Long version) {

    public record Item(@NotNull UUID variantId, @NotNull @PositiveQuantity BigDecimal quantity,
                       @NotNull @Money BigDecimal unitCost) {
    }
}
