package com.slsmart.inventory.dto;

import com.slsmart.shared.dto.AddressDto;
import java.time.Instant;
import java.util.UUID;

public record SupplierResponse(
        UUID id,
        String name,
        String tradeName,
        String document,
        String email,
        String phone,
        String notes,
        AddressDto address,
        boolean active,
        Instant createdAt,
        Instant updatedAt,
        Long version) {
}
