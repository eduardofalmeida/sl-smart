package com.slsmart.cash.service;

import java.time.Instant;
import java.util.UUID;

/** Caixa fechado (publicado na transação do fechamento; ouvintes reagem após o commit). */
public record CashSessionClosedEvent(UUID tenantId, UUID storeId, UUID sessionId, Instant openedAt) {
}
