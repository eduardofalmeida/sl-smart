package com.slsmart.kitchen.dto;

import com.slsmart.kitchen.domain.KitchenItemStatus;
import jakarta.validation.constraints.NotNull;

public record AdvanceTicketRequest(@NotNull KitchenItemStatus status) {
}
