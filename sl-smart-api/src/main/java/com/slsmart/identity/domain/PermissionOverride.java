package com.slsmart.identity.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import java.util.Objects;
import java.util.UUID;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

@Getter
@Embeddable
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class PermissionOverride {

    @Column(name = "tenant_id", nullable = false)
    private UUID tenantId;

    @Column(name = "permission_code", nullable = false)
    private String permissionCode;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private PermissionEffect effect;

    public PermissionOverride(UUID tenantId, String permissionCode, PermissionEffect effect) {
        this.tenantId = tenantId;
        this.permissionCode = permissionCode;
        this.effect = effect;
    }

    @Override
    public boolean equals(Object other) {
        return other instanceof PermissionOverride that && Objects.equals(permissionCode, that.permissionCode)
                && effect == that.effect;
    }

    @Override
    public int hashCode() {
        return Objects.hash(permissionCode, effect);
    }
}
