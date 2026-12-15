package com.slsmart.sales.dto;

import jakarta.validation.constraints.NotNull;
import java.util.UUID;

public record FavoriteRequest(@NotNull UUID variantId) {
}
