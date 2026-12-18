package com.slsmart.inventory.dto;

import java.util.List;
import java.util.UUID;

/** Pedidos em rascunho criados por fornecedor preferido e itens que ficaram de fora, com o motivo. */
public record ReplenishmentDraftResponse(List<PurchaseOrderResponse> orders, List<Skipped> skipped) {

    public record Skipped(UUID variantId, String displayName, String reason) {
    }
}
