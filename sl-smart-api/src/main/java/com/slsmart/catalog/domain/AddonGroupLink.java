package com.slsmart.catalog.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;
import java.util.Objects;
import java.util.UUID;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

/** Grupo de adicionais oferecido em um produto, na ordem de exibição. */
@Getter
@Embeddable
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class AddonGroupLink {

    @Column(name = "tenant_id", nullable = false)
    private UUID tenantId;

    @Column(name = "group_id", nullable = false)
    private UUID groupId;

    @Column(name = "sort_order", nullable = false)
    private int sortOrder;

    public AddonGroupLink(UUID tenantId, UUID groupId, int sortOrder) {
        this.tenantId = tenantId;
        this.groupId = groupId;
        this.sortOrder = sortOrder;
    }

    @Override
    public boolean equals(Object other) {
        return other instanceof AddonGroupLink that && Objects.equals(groupId, that.groupId)
                && sortOrder == that.sortOrder;
    }

    @Override
    public int hashCode() {
        return Objects.hash(groupId, sortOrder);
    }
}
