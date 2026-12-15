package com.slsmart.sales.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Pattern;
import java.util.List;

public record PaySaleRequest(
        @NotEmpty List<@Valid SalePaymentRequest> payments,
        @Pattern(regexp = "^$|^\\d{4,6}$", message = "PIN deve ter 4 a 6 dígitos.") String pin) {
}
