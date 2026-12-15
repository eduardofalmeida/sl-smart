package com.slsmart.customers.dto;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

public record CustomerResponse(
        UUID id,
        String name,
        String document,
        String email,
        String phone,
        String notes,
        BigDecimal creditLimit,
        BigDecimal creditBalance,
        BigDecimal creditAvailable,
        int loyaltyPoints,
        boolean marketingConsent,
        Instant consentAt,
        boolean active,
        Instant lastPurchaseAt,
        BigDecimal averageTicket,
        long purchaseCount,
        List<CustomerAddressResponse> addresses,
        Instant createdAt,
        Instant updatedAt,
        Long version) {
}
