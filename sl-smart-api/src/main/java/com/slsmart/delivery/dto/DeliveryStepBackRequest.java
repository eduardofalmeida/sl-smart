package com.slsmart.delivery.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** Motivo obrigatório para voltar uma etapa do pedido (D-123). */
public record DeliveryStepBackRequest(@NotBlank @Size(max = 255) String reason) {
}
