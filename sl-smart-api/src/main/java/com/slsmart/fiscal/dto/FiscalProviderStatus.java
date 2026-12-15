package com.slsmart.fiscal.dto;

public record FiscalProviderStatus(
        String provider,
        boolean mock,
        boolean homologated,
        boolean certificateConfigured,
        String message) {
}
