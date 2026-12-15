package com.slsmart.delivery.dto;

import com.slsmart.delivery.domain.FulfillmentType;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.List;

public record PublicQuoteRequest(
        @NotNull FulfillmentType fulfillment,
        @Size(max = 10) String zipCode,
        @Size(max = 40) String couponCode,
        @NotEmpty List<@Valid PublicCheckoutLine> items) {
}
