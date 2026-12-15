package com.slsmart.identity.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;
import java.util.Objects;
import java.util.UUID;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

@Getter
@Embeddable
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class RoleAssignment {

    @Column(name = "tenant_id", nullable = false)
    private UUID tenantId;

    @Column(name = "role_code", nullable = false)
    private String roleCode;

    public RoleAssignment(UUID tenantId, String roleCode) {
        this.tenantId = tenantId;
        this.roleCode = roleCode;
    }

    @Override
    public boolean equals(Object other) {
        return other instanceof RoleAssignment that && Objects.equals(roleCode, that.roleCode);
    }

    @Override
    public int hashCode() {
        return Objects.hash(roleCode);
    }
}
