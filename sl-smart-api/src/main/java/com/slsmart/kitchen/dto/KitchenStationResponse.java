package com.slsmart.kitchen.dto;

import java.util.UUID;

public record KitchenStationResponse(
        UUID id,
        UUID storeId,
        String name,
        String code,
        int alertAfterMinutes,
        int sortOrder,
        boolean active,
        Long version) {
}
