package com.slsmart.dining.dto;

import jakarta.validation.constraints.NotNull;
import java.util.UUID;

public record TransferTabRequest(@NotNull UUID tableId) {
}
