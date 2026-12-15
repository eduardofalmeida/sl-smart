package com.slsmart.tenant.dto;

import com.slsmart.shared.dto.AddressDto;
import com.slsmart.tenant.domain.TenantStatus;
import java.time.Instant;
import java.util.UUID;

public record CompanyResponse(
        UUID id,
        String legalName,
        String tradeName,
        String document,
        String email,
        String phone,
        AddressDto address,
        String timezone,
        String locale,
        String currency,
        TenantStatus status,
        Instant createdAt,
        Instant updatedAt,
        Long version) {
}
