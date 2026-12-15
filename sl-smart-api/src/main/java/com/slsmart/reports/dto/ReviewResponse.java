package com.slsmart.reports.dto;

import java.time.Instant;
import java.util.UUID;

public record ReviewResponse(UUID id, UUID saleId, int rating, String comment, Instant createdAt) {
}
