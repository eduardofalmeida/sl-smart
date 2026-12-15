package com.slsmart.customers.dto;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

public record CustomerExportResponse(
        UUID id,
        String name,
        String document,
        String email,
        String phone,
        String notes,
        boolean marketingConsent,
        Instant consentAt,
        boolean active,
        List<CustomerAddressResponse> addresses,
        Instant exportedAt) {
}
