package com.slsmart.dining.dto;

import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import java.util.List;
import java.util.UUID;

/** Move itens desta comanda para outra comanda aberta da loja (D-125). */
public record MoveTabItemsRequest(
        @NotNull UUID targetTabId,
        @NotEmpty List<@NotNull UUID> itemIds) {
}
