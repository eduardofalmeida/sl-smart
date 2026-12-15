package com.slsmart.inventory.dto;

import com.slsmart.shared.validation.PositiveQuantity;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

public record ReceivePurchaseRequest(@NotEmpty @Valid List<Item> items) {

    public record Item(
            @NotNull UUID itemId,
            @NotNull @PositiveQuantity BigDecimal quantity,
            @Size(max = 40) String lotCode,
            LocalDate expiryDate) {
    }
}
