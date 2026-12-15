package com.slsmart.experience.dto;

import java.util.UUID;

public record UpsellItem(UUID variantId, String displayName, long times) {
}
