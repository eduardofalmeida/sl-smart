package com.slsmart.delivery.dto;

import com.slsmart.delivery.domain.FulfillmentType;
import com.slsmart.sales.domain.PaymentKind;
import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.util.List;

public record PublicCheckoutRequest(
        @NotNull FulfillmentType fulfillment,
        @NotBlank @Size(max = 120) String customerName,
        @NotBlank @Size(max = 20) String customerPhone,
        @Size(max = 20) String customerDocument,
        @Size(max = 10) String zipCode,
        @Size(max = 160) String street,
        @Size(max = 20) String addressNumber,
        @Size(max = 80) String complement,
        @Size(max = 80) String district,
        @Size(max = 80) String city,
        @Size(max = 2) String state,
        @Size(max = 40) String couponCode,
        /** Forma única; use `payments` para misto (1–2 meios). */
        PaymentKind paymentKind,
        @DecimalMin("0") @Digits(integer = 12, fraction = 2) BigDecimal changeFor,
        @Size(max = 2) List<@Valid PublicCheckoutPayment> payments,
        /** Pontos a resgatar (1 ponto = R$ 1,00). Validado no servidor. */
        @Min(0) @Max(1_000_000) Integer redeemPoints,
        boolean adultConfirmed,
        @Size(max = 255) String notes,
        @NotEmpty List<@Valid PublicCheckoutLine> items) {
}
