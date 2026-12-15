package com.slsmart.customers.dto;

import com.slsmart.customers.domain.CampaignStatus;
import java.time.Instant;
import java.util.UUID;

public record CampaignResponse(
        UUID id,
        String title,
        String body,
        CampaignStatus status,
        Instant sentAt,
        int recipientCount,
        Instant createdAt,
        Instant updatedAt,
        Long version) {
}
