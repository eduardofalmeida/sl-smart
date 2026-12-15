package com.slsmart.finance.dto;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.UUID;

public record AccountRequest(
        UUID customerId,
        UUID supplierId,
        @NotNull UUID categoryId,
        UUID costCenterId,
        @NotBlank @Size(max = 160) String description,
        @NotNull @DecimalMin("0.01") @Digits(integer = 12, fraction = 2) BigDecimal amount,
        @NotNull LocalDate dueDate,
        @Min(1) Integer recurrenceIntervalDays,
        @Size(max = 160) String attachmentName,
        @Size(max = 255) String notes) {
}
