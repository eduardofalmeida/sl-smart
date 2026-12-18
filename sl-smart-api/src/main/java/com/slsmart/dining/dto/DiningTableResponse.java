package com.slsmart.dining.dto;

import com.slsmart.dining.domain.TabStatus;
import com.slsmart.dining.domain.TableStatus;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

public record DiningTableResponse(
        UUID id,
        UUID storeId,
        String name,
        int seats,
        TableStatus status,
        int posX,
        int posY,
        boolean active,
        String qrToken,
        UUID openTabId,
        String openTabNumber,
        int openTabCount,
        BigDecimal openTotal,
        List<OpenTab> openTabs,
        Instant updatedAt,
        Long version) {

    /** Comanda aberta na mesa, para o mapa escolher em qual entrar (D-125). */
    public record OpenTab(UUID id, String number, String guestName, TabStatus status, BigDecimal total) {
    }
}
