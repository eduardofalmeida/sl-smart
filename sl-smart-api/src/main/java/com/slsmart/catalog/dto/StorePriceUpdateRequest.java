package com.slsmart.catalog.dto;

import com.slsmart.shared.validation.Money;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

/** Alteração em lote de preços e disponibilidade na loja selecionada (cabeçalho X-Store-Id). */
public record StorePriceUpdateRequest(
        @Size(max = 500) List<@Valid @NotNull Price> prices,
        @Size(max = 500) List<@Valid @NotNull Availability> availability) {

    public record Price(
            @NotNull UUID variantId,
            @Schema(description = "Preço da loja; vazio para voltar ao preço base.") @Money BigDecimal salePrice) {
    }

    public record Availability(@NotNull UUID productId, @NotNull Boolean available) {
    }
}
