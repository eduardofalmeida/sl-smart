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

    /**
     * Com {@code packaged = true}, quantidade e custo estão na embalagem de compra da variação (caixa, fardo);
     * o recebimento converte para a unidade de estoque (D-126).
     */
    public record Item(@NotNull UUID variantId, @NotNull @PositiveQuantity BigDecimal quantity,
                       @NotNull @Money BigDecimal unitCost, Boolean packaged) {

        public Item(UUID variantId, BigDecimal quantity, BigDecimal unitCost) {
            this(variantId, quantity, unitCost, null);
        }
    }
}
