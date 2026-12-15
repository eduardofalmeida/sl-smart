package com.slsmart.sales.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.util.UUID;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.TenantId;

@Entity
@Table(name = "sale_item_addon")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class SaleItemAddon {

    @Id
    private UUID id;

    @TenantId
    @Column(name = "tenant_id", nullable = false, updatable = false)
    private UUID tenantId;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "sale_item_id", nullable = false, updatable = false)
    private SaleItem item;

    @Column(name = "addon_id", nullable = false, updatable = false)
    private UUID addonId;

    @Column(nullable = false)
    private String name;

    @Column(nullable = false)
    private BigDecimal price;

    @Column(name = "sort_order", nullable = false)
    private int sortOrder;

    SaleItemAddon(SaleItem item, UUID addonId, String name, BigDecimal price, int sortOrder) {
        this.id = UUID.randomUUID();
        this.tenantId = item.getTenantId();
        this.item = item;
        this.addonId = addonId;
        this.name = name;
        this.price = price;
        this.sortOrder = sortOrder;
    }
}
