package com.slsmart.sales.dto;

import com.slsmart.cash.dto.CashSessionResponse;
import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

public record PosContextResponse(
        CashSessionResponse session,
        Operator operator,
        List<PaymentMethodResponse> paymentMethods,
        List<Category> categories,
        List<UUID> favoriteVariantIds) {

    public record Operator(BigDecimal maxDiscountPercent, boolean hasOperationPin) {
    }

    public record Category(UUID id, String name, UUID parentId) {
    }
}
