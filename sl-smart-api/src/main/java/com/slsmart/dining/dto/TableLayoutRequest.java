package com.slsmart.dining.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import java.util.List;
import java.util.UUID;

public record TableLayoutRequest(
        @NotEmpty List<@Valid Position> tables) {

    public record Position(
            @NotNull UUID id,
            @Min(0) @Max(2000) int posX,
            @Min(0) @Max(2000) int posY,
            @NotNull Long version) {
    }
}
