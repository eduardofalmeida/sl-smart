package com.slsmart.tenant.dto;

import com.slsmart.shared.dto.AddressDto;
import com.slsmart.tenant.domain.StoreType;
import java.time.Instant;
import java.util.UUID;

public record StoreResponse(
        UUID id,
        String name,
        String slug,
        StoreType type,
        String document,
        String email,
        String phone,
        String whatsapp,
        AddressDto address,
        String timezone,
        String primaryColor,
        boolean active,
        Instant createdAt,
        Instant updatedAt,
        Long version,
        String logoUrl,
        String logoThumbnailUrl) {

    public StoreResponse withLogo(String url, String thumbnailUrl) {
        return new StoreResponse(id, name, slug, type, document, email, phone, whatsapp, address, timezone,
                primaryColor, active, createdAt, updatedAt, version, url, thumbnailUrl);
    }
}
