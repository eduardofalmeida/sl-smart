package com.slsmart.offline.dto;

import com.slsmart.catalog.dto.StoreItem;
import com.slsmart.sales.dto.PaymentMethodResponse;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

public record OfflineSnapshot(
        Instant generatedAt,
        UUID storeId,
        List<StoreItem> items,
        List<PaymentMethodResponse> paymentMethods) {
}
