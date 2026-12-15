package com.slsmart.customers.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record CampaignRequest(
        @NotBlank @Size(max = 120) String title,
        @NotBlank @Size(max = 500) String body) {
}
