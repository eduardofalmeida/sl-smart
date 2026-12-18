package com.slsmart.inventory.dto;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.List;
import java.util.UUID;

/** Variações escolhidas na tela de reposição; vazio = todas as sugestões da loja (D-127). */
public record ReplenishmentDraftRequest(@Size(max = 500) List<@NotNull UUID> variantIds) {
}
