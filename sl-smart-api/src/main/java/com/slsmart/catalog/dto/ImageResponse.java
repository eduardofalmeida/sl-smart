package com.slsmart.catalog.dto;

import java.util.UUID;

public record ImageResponse(UUID id, String url, String thumbnailUrl, int width, int height) {
}
