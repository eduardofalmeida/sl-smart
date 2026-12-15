package com.slsmart.whatsapp.service;

import java.util.UUID;

public record DeliveryNotifyEvent(UUID tenantId, UUID storeId, UUID orderId, String templateCode, String destination) {
}
