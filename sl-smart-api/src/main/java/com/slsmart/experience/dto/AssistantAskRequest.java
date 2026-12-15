package com.slsmart.experience.dto;

import jakarta.validation.constraints.Size;
import java.time.Instant;

/** Informe {@code key} do catálogo ou {@code prompt} em linguagem natural (resolvido para uma chave). */
public record AssistantAskRequest(
        @Size(max = 40) String key,
        @Size(max = 500) String prompt,
        Instant from,
        Instant to,
        boolean allStores) {
}
