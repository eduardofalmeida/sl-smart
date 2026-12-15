package com.slsmart.identity.dto;

import com.slsmart.identity.domain.PermissionEffect;
import com.slsmart.identity.domain.UserStatus;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;

public record UserResponse(
        UUID id,
        String email,
        String fullName,
        String phone,
        UserStatus status,
        List<String> roles,
        List<UUID> storeIds,
        Map<String, PermissionEffect> permissionOverrides,
        List<String> effectivePermissions,
        boolean mustChangePassword,
        boolean locked,
        Instant lastLoginAt,
        Instant createdAt,
        Instant updatedAt,
        Long version,
        BigDecimal maxDiscountPercent,
        boolean hasOperationPin) {
}
