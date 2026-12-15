package com.slsmart.tenant.dto;

public record WebhookSecretsResponse(
        String payment,
        String billing,
        String marketplace) {
}
