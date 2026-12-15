package com.slsmart.dining.dto;

import com.slsmart.dining.domain.TabType;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.UUID;

public record OpenTabRequest(
        @NotNull TabType type,
        UUID tableId,
        @Size(max = 120) String guestName,
        @Size(max = 40) String cardCode,
        @Min(1) @Max(99) Integer covers,
        @Size(max = 255) String notes) {
}
