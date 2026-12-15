package com.slsmart.catalog.domain;

import com.slsmart.shared.domain.AuditableEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import java.util.UUID;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.TenantId;

/** Categoria do catálogo. Dois níveis: categorias raiz e subcategorias. */
@Entity
@Table(name = "category")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Category extends AuditableEntity {

    @TenantId
    @Column(name = "tenant_id", nullable = false, updatable = false)
    private UUID tenantId;

    @Column(name = "parent_id")
    private UUID parentId;

    @Column(nullable = false)
    private String name;

    private String description;

    @Column(name = "sort_order", nullable = false)
    private int sortOrder;

    @Column(nullable = false)
    private boolean active;

    public Category(UUID tenantId, UUID parentId, String name, String description, int sortOrder) {
        this.tenantId = tenantId;
        this.active = true;
        update(parentId, name, description, sortOrder);
    }

    public void update(UUID parentId, String name, String description, int sortOrder) {
        this.parentId = parentId;
        this.name = name;
        this.description = description;
        this.sortOrder = sortOrder;
    }

    public boolean isRoot() {
        return parentId == null;
    }

    public void activate() {
        this.active = true;
    }

    public void deactivate() {
        this.active = false;
    }
}
