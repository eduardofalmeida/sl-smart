package com.slsmart.marketplace.dto;

import com.slsmart.delivery.dto.PublicCheckoutRequest;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record MarketplaceIngestRequest(
        @NotBlank @Size(max = 32) String provider,
        @NotBlank @Size(max = 80) String externalOrderId,
        @NotNull @Valid PublicCheckoutRequest order) {
}
