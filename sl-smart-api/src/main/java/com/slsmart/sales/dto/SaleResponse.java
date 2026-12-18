package com.slsmart.sales.dto;

import com.slsmart.sales.domain.PaymentKind;
import com.slsmart.sales.domain.PaymentStatus;
import com.slsmart.sales.domain.SaleStatus;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

public record SaleResponse(
        UUID id,
        UUID storeId,
        UUID sessionId,
        UUID tabId,
        String number,
        SaleStatus status,
        UUID operatorId,
        UUID customerId,
        String customerDocument,
        String notes,
        BigDecimal subtotal,
        BigDecimal discountAmount,
        BigDecimal surchargeAmount,
        BigDecimal serviceFeeAmount,
        UUID waiterId,
        BigDecimal total,
        BigDecimal changeAmount,
        boolean stockApplied,
        @io.swagger.v3.oas.annotations.media.Schema(description = "Insumos que faltaram nesta venda (D-126).")
        List<String> stockWarnings,
        Instant cancelledAt,
        String cancelReason,
        List<Item> items,
        List<PaymentLine> payments,
        Instant createdAt,
        Instant updatedAt,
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
            List<Addon> addons) {
    }

    public record Addon(UUID addonId, String name, BigDecimal price) {
    }

    public record PaymentLine(
            UUID id,
            UUID paymentMethodId,
            PaymentKind kind,
            BigDecimal amount,
            BigDecimal receivedAmount,
            BigDecimal changeAmount,
            PaymentStatus status,
            String externalRef,
            String pspProvider) {
    }
}
