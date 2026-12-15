package com.slsmart.customers.dto;

import com.slsmart.shared.dto.AddressDto;
import java.util.UUID;

public record CustomerAddressResponse(
        UUID id,
        String label,
        boolean defaultAddress,
        AddressDto address,
        Long version) {
}
