package com.slsmart.marketplace.dto;

import java.util.UUID;

public record MarketplaceIngestResponse(
        UUID marketplaceOrderId,
        String provider,
        String externalOrderId,
        UUID deliveryOrderId,
        String trackingCode,
        String status) {
}
