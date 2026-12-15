package com.slsmart.dining.dto;

import jakarta.validation.constraints.NotNull;
import java.util.UUID;

public record MergeTabRequest(@NotNull UUID sourceTabId) {
}
