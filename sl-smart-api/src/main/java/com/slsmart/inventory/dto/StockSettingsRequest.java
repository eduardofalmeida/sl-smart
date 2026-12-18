package com.slsmart.inventory.dto;

import com.slsmart.tenant.domain.StockShortagePolicy;
import jakarta.validation.constraints.NotNull;

/** Regra da loja para venda com insumo insuficiente (D-126). */
public record StockSettingsRequest(@NotNull StockShortagePolicy shortagePolicy) {
}
