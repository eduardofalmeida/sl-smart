package com.slsmart.sales.domain;

import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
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

@Entity
@Table(name = "sale_item")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class SaleItem {

    @Id
    private UUID id;

    @TenantId
    @Column(name = "tenant_id", nullable = false, updatable = false)
    private UUID tenantId;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "sale_id", nullable = false, updatable = false)
    private Sale sale;

    @Column(name = "variant_id", nullable = false, updatable = false)
    private UUID variantId;

    @Column(name = "product_id", nullable = false, updatable = false)
    private UUID productId;

    @Column(name = "display_name", nullable = false)
    private String displayName;

    @Column(nullable = false)
    private BigDecimal quantity;

    @Column(name = "unit_price", nullable = false)
    private BigDecimal unitPrice;

    @Column(name = "addon_total", nullable = false)
    private BigDecimal addonTotal;

    @Column(name = "line_total", nullable = false)
    private BigDecimal lineTotal;

    private String notes;

    @Column(name = "sort_order", nullable = false)
    private int sortOrder;

    @OneToMany(mappedBy = "item", cascade = CascadeType.ALL, orphanRemoval = true)
    @OrderBy("sortOrder")
    private List<SaleItemAddon> addons = new ArrayList<>();

    SaleItem(Sale sale, UUID variantId, UUID productId, String displayName, BigDecimal quantity,
             BigDecimal unitPrice, String notes, int sortOrder) {
        this.id = UUID.randomUUID();
        this.tenantId = sale.getTenantId();
        this.sale = sale;
        this.variantId = variantId;
        this.productId = productId;
        this.displayName = displayName;
        this.quantity = quantity;
        this.unitPrice = unitPrice;
        this.addonTotal = BigDecimal.ZERO.setScale(2);
        this.lineTotal = quantity.multiply(unitPrice).setScale(2, java.math.RoundingMode.HALF_UP);
        this.notes = notes;
        this.sortOrder = sortOrder;
    }

    public void addAddon(UUID addonId, String name, BigDecimal price) {
        BigDecimal value = price.setScale(2, java.math.RoundingMode.HALF_UP);
        addons.add(new SaleItemAddon(this, addonId, name, value, addons.size()));
        addonTotal = addonTotal.add(value.multiply(quantity).setScale(2, java.math.RoundingMode.HALF_UP));
        lineTotal = quantity.multiply(unitPrice).add(addonTotal).setScale(2, java.math.RoundingMode.HALF_UP);
    }
}
