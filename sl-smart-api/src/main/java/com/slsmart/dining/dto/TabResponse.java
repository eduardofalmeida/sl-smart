package com.slsmart.dining.dto;

import com.slsmart.dining.domain.TabItemStatus;
import com.slsmart.dining.domain.TabStatus;
import com.slsmart.dining.domain.TabType;
import com.slsmart.sales.dto.SaleResponse;
import io.swagger.v3.oas.annotations.media.Schema;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

public record TabResponse(
        UUID id,
        UUID storeId,
        TabType type,
        TabStatus status,
        String number,
        UUID tableId,
        String tableName,
        UUID openedBy,
        String guestName,
        String cardCode,
        String qrToken,
        int covers,
        String notes,
        String customerDocument,
        UUID customerId,
        String customerName,
        BigDecimal subtotal,
        BigDecimal discountAmount,
        BigDecimal surchargeAmount,
        @Schema(description = "Percentual da taxa de serviço gravado na abertura; ausente = comanda sem taxa (D-124).")
        BigDecimal serviceFeePercent,
        boolean serviceFeeWaived,
        String serviceFeeReason,
        @Schema(description = "Taxa sobre os itens em aberto que não são isentos; já somada ao total.")
        BigDecimal serviceFeeAmount,
        BigDecimal total,
        List<Item> items,
        SaleResponse sale,
        Instant createdAt,
        Instant updatedAt,
        Instant closedAt,
        Long version) {

    public record Item(
            UUID id,
            UUID variantId,
            UUID productId,
            String displayName,
            BigDecimal quantity,
            BigDecimal unitPrice,
            BigDecimal addonTotal,
            BigDecimal lineTotal,
            String notes,
            TabItemStatus status,
            boolean sendToKitchen,
            boolean alerted,
            boolean billed,
            boolean serviceFeeExempt,
            Instant sentAt,
            List<Addon> addons) {
    }

    public record Addon(UUID addonId, String name, BigDecimal price) {
    }
}
