package com.slsmart.sales.payments;

import java.util.UUID;

public record PaymentWebhookAck(UUID paymentId, String externalRef, String status) {
}
