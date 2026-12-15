package com.slsmart.dining.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Size;
import java.util.List;

public record PublicTableOrderRequest(
        @Size(max = 120) String guestName,
        @NotEmpty List<@Valid TabItemRequest> items) {
}
