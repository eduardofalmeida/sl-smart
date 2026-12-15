package com.slsmart.delivery.dto;

import jakarta.validation.constraints.Size;
import java.util.UUID;

public record DeliveryActionRequest(
        @Size(max = 255) String reason,
        UUID courierId,
        UUID paymentMethodId) {
}
