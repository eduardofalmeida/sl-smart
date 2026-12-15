package com.slsmart.sales.dto;

import com.slsmart.sales.domain.PaymentKind;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record PaymentMethodRequest(
        @NotBlank @Size(max = 80) String name,
        @NotNull PaymentKind kind,
        boolean opensDrawer,
        boolean requiresConfirmation,
        int sortOrder,
        Long version) {
}
