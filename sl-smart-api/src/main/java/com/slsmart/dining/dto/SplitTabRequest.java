package com.slsmart.dining.dto;

import jakarta.validation.constraints.NotEmpty;
import java.util.List;
import java.util.UUID;

public record SplitTabRequest(@NotEmpty List<@jakarta.validation.constraints.NotNull UUID> itemIds) {
}
