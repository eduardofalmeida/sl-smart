package com.slsmart.dining.dto;

import com.slsmart.sales.dto.SalePaymentRequest;
import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

public record CloseTabRequest(
        List<@jakarta.validation.constraints.NotNull UUID> itemIds,
        @DecimalMin("0") @Digits(integer = 12, fraction = 2) BigDecimal discountAmount,
        @DecimalMin("0") @Digits(integer = 12, fraction = 2) BigDecimal surchargeAmount,
        UUID customerId,
        @Pattern(regexp = "^$|^[0-9A-Za-z./-]{11,20}$", message = "Informe um CPF ou CNPJ válido.")
        String customerDocument,
        @Size(max = 255) String notes,
        @NotEmpty List<@Valid SalePaymentRequest> payments,
        @Pattern(regexp = "^$|^\\d{4,6}$", message = "PIN deve ter 4 a 6 dígitos.") String pin) {
}
