package com.slsmart.dining.domain;

import com.slsmart.cash.domain.CashSession;
import com.slsmart.shared.exception.BusinessRuleException;
import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.OneToMany;
import jakarta.persistence.OrderBy;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.TenantId;

@Entity
@Table(name = "tab_item")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class TabItem {

    @Id
    private UUID id;

    @TenantId
    @Column(name = "tenant_id", nullable = false, updatable = false)
    private UUID tenantId;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "tab_id", nullable = false)
    private Tab tab;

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

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private TabItemStatus status;

    @Column(name = "send_to_kitchen", nullable = false)
    private boolean sendToKitchen;

    @Column(name = "sent_at")
    private Instant sentAt;

    @Column(nullable = false)
    private boolean alerted;

    @Column(nullable = false)
    private boolean billed;

    @Column(name = "sale_id")
    private UUID saleId;

    @Column(name = "sort_order", nullable = false)
    private int sortOrder;

    @Column(name = "service_fee_exempt", nullable = false)
    private boolean serviceFeeExempt;

    @OneToMany(mappedBy = "item", cascade = CascadeType.ALL, orphanRemoval = true)
    @OrderBy("sortOrder")
    private List<TabItemAddon> addons = new ArrayList<>();

    TabItem(Tab tab, UUID variantId, UUID productId, String displayName, BigDecimal quantity, BigDecimal unitPrice,
            String notes, boolean sendToKitchen, int sortOrder) {
        this.id = UUID.randomUUID();
        this.tenantId = tab.getTenantId();
        this.tab = tab;
        this.variantId = variantId;
        this.productId = productId;
        this.displayName = displayName;
        this.quantity = quantity.setScale(3, RoundingMode.HALF_UP);
        this.unitPrice = CashSession.money(unitPrice);
        this.addonTotal = BigDecimal.ZERO.setScale(2);
        this.notes = notes;
        this.status = TabItemStatus.PENDING;
        this.sendToKitchen = sendToKitchen;
        this.alerted = false;
        this.billed = false;
        this.sortOrder = sortOrder;
        recalc();
    }

    public void addAddon(UUID addonId, String name, BigDecimal price) {
        BigDecimal value = CashSession.money(price);
        addons.add(new TabItemAddon(this, addonId, name, value, addons.size()));
        recalc();
    }

    public void update(BigDecimal quantity, String notes) {
        ensureMutable();
        this.quantity = quantity.setScale(3, RoundingMode.HALF_UP);
        this.notes = notes;
        recalc();
        if (wasSent()) {
            this.alerted = true;
        }
    }

    public void markSent(Instant at) {
        if (!sendToKitchen) {
            throw new BusinessRuleException("Este item não vai à cozinha.");
        }
        if (status != TabItemStatus.PENDING) {
            throw new BusinessRuleException("O item \"" + displayName + "\" já foi enviado à cozinha.");
        }
        this.status = TabItemStatus.SENT;
        this.sentAt = at;
        this.alerted = false;
    }

    public void syncKitchen(TabItemStatus kitchenStatus) {
        if (status == TabItemStatus.CANCELLED || status == TabItemStatus.BILLED) {
            return;
        }
        this.status = kitchenStatus;
    }

    public void cancel() {
        if (status == TabItemStatus.BILLED) {
            throw new BusinessRuleException("Item já faturado não pode ser cancelado.");
        }
        if (status == TabItemStatus.CANCELLED) {
            throw new BusinessRuleException("O item já está cancelado.");
        }
        if (wasSent()) {
            this.alerted = true;
        }
        this.status = TabItemStatus.CANCELLED;
    }

    public void markBilled(UUID saleId) {
        if (status == TabItemStatus.CANCELLED) {
            throw new BusinessRuleException("Item cancelado não entra no fechamento.");
        }
        if (billed) {
            throw new BusinessRuleException("Item já faturado.");
        }
        this.billed = true;
        this.saleId = saleId;
        this.status = TabItemStatus.BILLED;
    }

    /** Isenção da taxa de serviço copiada do catálogo no lançamento (D-124). */
    public void markServiceFeeExempt(boolean exempt) {
        this.serviceFeeExempt = exempt;
    }

    public void moveTo(Tab destination, int sortOrder) {
        ensureOpenSource();
        this.tab = destination;
        this.tenantId = destination.getTenantId();
        this.sortOrder = sortOrder;
    }

    public boolean billable() {
        return !billed && status != TabItemStatus.CANCELLED;
    }

    public boolean pendingKitchen() {
        return sendToKitchen && status == TabItemStatus.PENDING;
    }

    public boolean wasSent() {
        return sentAt != null || status == TabItemStatus.SENT || status == TabItemStatus.PREPARING
                || status == TabItemStatus.READY || status == TabItemStatus.DELIVERED;
    }

    private void ensureMutable() {
        if (status == TabItemStatus.CANCELLED || status == TabItemStatus.BILLED) {
            throw new BusinessRuleException("Este item não pode mais ser alterado.");
        }
    }

    private void ensureOpenSource() {
        if (status == TabItemStatus.BILLED) {
            throw new BusinessRuleException("Item faturado não pode ser transferido.");
        }
    }

    private void recalc() {
        BigDecimal addonsPerUnit = addons.stream().map(TabItemAddon::getPrice)
                .reduce(BigDecimal.ZERO, BigDecimal::add).setScale(2, RoundingMode.HALF_UP);
        this.addonTotal = addonsPerUnit.multiply(quantity).setScale(2, RoundingMode.HALF_UP);
        this.lineTotal = unitPrice.multiply(quantity).add(addonTotal).setScale(2, RoundingMode.HALF_UP);
    }
}
