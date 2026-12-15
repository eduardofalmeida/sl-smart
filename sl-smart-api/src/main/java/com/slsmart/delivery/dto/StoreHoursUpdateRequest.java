package com.slsmart.delivery.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import java.time.LocalTime;
import java.util.List;

public record StoreHoursUpdateRequest(@NotEmpty List<@Valid Day> days) {

    public record Day(
            @Min(1) @Max(7) int weekday,
            LocalTime openTime,
            LocalTime closeTime,
            boolean closed,
            Long version) {
    }
}
