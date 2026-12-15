package com.slsmart.catalog.dto;

import com.slsmart.catalog.domain.DiscountType;
import com.slsmart.catalog.domain.PriceRuleTarget;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;
import java.util.Set;
import java.util.UUID;

public record PriceRuleRequest(
        @NotBlank @Size(max = 80) String name,
        @Size(max = 255) String description,
        @NotNull DiscountType discountType,
        @Schema(description = "Percentual (0–100), valor a descontar ou preço fixo, conforme o tipo.")
        @NotNull @DecimalMin("0.00") @Digits(integer = 10, fraction = 2) BigDecimal discountValue,
        LocalDate startDate,
        LocalDate endDate,
        @Schema(description = "Dias da semana; vazio para todos.") Set<@NotNull DayOfWeek> daysOfWeek,
        @Schema(description = "Início da janela de horário (happy hour); exige endTime.", type = "string",
                example = "17:00") LocalTime startTime,
        @Schema(description = "Fim da janela; se menor que o início, a janela atravessa a meia-noite.", type = "string",
                example = "20:00") LocalTime endTime,
        @NotEmpty @Size(max = 200) List<@Valid @NotNull Target> targets,
        @Schema(description = "Lojas da promoção; vazio para todas (somente proprietário).")
        @Size(max = 100) List<@NotNull UUID> storeIds,
        @Schema(description = "Obrigatório na edição (controle de concorrência).") Long version) {

    public record Target(@NotNull PriceRuleTarget.Kind kind, @NotNull UUID id) {
    }
}
