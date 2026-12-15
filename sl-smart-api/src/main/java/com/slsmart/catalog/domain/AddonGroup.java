package com.slsmart.catalog.domain;

import com.slsmart.shared.domain.AuditableEntity;
import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.OneToMany;
import jakarta.persistence.OrderBy;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.TenantId;

/** Grupo de adicionais reutilizável (ex.: "Adicionais do lanche", "Ponto da carne"). */
@Entity
@Table(name = "product_addon_group")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class AddonGroup extends AuditableEntity {

    @TenantId
    @Column(name = "tenant_id", nullable = false, updatable = false)
    private UUID tenantId;

    @Column(nullable = false)
    private String name;

    private String description;

    @Column(name = "min_select", nullable = false)
    private int minSelect;

    @Column(name = "max_select", nullable = false)
    private int maxSelect;

    @Column(nullable = false)
    private boolean active;

    @OneToMany(mappedBy = "group", cascade = CascadeType.ALL, orphanRemoval = true)
    @OrderBy("sortOrder")
    private List<Addon> options = new ArrayList<>();

    public AddonGroup(UUID tenantId, String name, String description, int minSelect, int maxSelect) {
        this.tenantId = tenantId;
        this.active = true;
        update(name, description, minSelect, maxSelect);
    }

    public void update(String name, String description, int minSelect, int maxSelect) {
        this.name = name;
        this.description = description;
        this.minSelect = minSelect;
        this.maxSelect = maxSelect;
    }

    public Addon addOption(String name, BigDecimal price, boolean active, int sortOrder) {
        Addon option = new Addon(this, name, price, active, sortOrder);
        options.add(option);
        return option;
    }

    public void activate() {
        this.active = true;
    }

    public void deactivate() {
        this.active = false;
    }
}
