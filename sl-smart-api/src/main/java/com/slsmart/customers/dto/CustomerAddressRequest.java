package com.slsmart.customers.dto;

import com.slsmart.shared.dto.AddressDto;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record CustomerAddressRequest(
        @NotBlank @Size(max = 40) String label,
        Boolean defaultAddress,
        @NotNull @Valid AddressDto address) {
}
