package com.slsmart.delivery.domain;

import com.slsmart.cash.domain.CashSession;
import com.slsmart.shared.domain.AuditableEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.util.UUID;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.TenantId;

@Entity
@Table(name = "store_settings")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class StoreSettings extends AuditableEntity {

    @TenantId
    @Column(name = "tenant_id", nullable = false, updatable = false)
    private UUID tenantId;

    @Column(name = "store_id", nullable = false, updatable = false)
    private UUID storeId;

    @Column(name = "accepting_orders", nullable = false)
    private boolean acceptingOrders;

    @Column(name = "delivery_enabled", nullable = false)
    private boolean deliveryEnabled;

    @Column(name = "pickup_enabled", nullable = false)
    private boolean pickupEnabled;

    @Column(name = "min_order_amount", nullable = false)
    private BigDecimal minOrderAmount;

    @Column(name = "prep_minutes", nullable = false)
    private int prepMinutes;

    @Column(name = "service_fee", nullable = false)
    private BigDecimal serviceFee;

    @Enumerated(EnumType.STRING)
    @Column(name = "stock_deduct_on", nullable = false)
    private StockDeductOn stockDeductOn;

    @Column(name = "require_adult", nullable = false)
    private boolean requireAdult;

    @Column(name = "commission_percent", nullable = false)
    private BigDecimal commissionPercent;

    @Enumerated(EnumType.STRING)
    @Column(name = "storefront_theme", nullable = false)
    private StorefrontTheme storefrontTheme;

    public StoreSettings(UUID tenantId, UUID storeId) {
        this.tenantId = tenantId;
        this.storeId = storeId;
        this.acceptingOrders = true;
        this.deliveryEnabled = true;
        this.pickupEnabled = true;
        this.minOrderAmount = BigDecimal.ZERO.setScale(2);
        this.prepMinutes = 30;
        this.serviceFee = BigDecimal.ZERO.setScale(2);
        this.stockDeductOn = StockDeductOn.DELIVER;
        this.requireAdult = true;
        this.commissionPercent = BigDecimal.ZERO.setScale(2);
        this.storefrontTheme = StorefrontTheme.LIGHT;
    }

    public void setCommissionPercent(BigDecimal value) {
        BigDecimal percent = CashSession.money(value == null ? BigDecimal.ZERO : value);
        if (percent.signum() < 0 || percent.compareTo(new BigDecimal("100")) > 0) {
            throw new com.slsmart.shared.exception.BusinessRuleException("A comissão deve estar entre 0 e 100.");
        }
        this.commissionPercent = percent;
        touch();
    }

    public void update(boolean deliveryEnabled, boolean pickupEnabled, BigDecimal minOrder, int prepMinutes,
                       BigDecimal serviceFee, StockDeductOn deductOn, boolean requireAdult,
                       StorefrontTheme storefrontTheme) {
        this.deliveryEnabled = deliveryEnabled;
        this.pickupEnabled = pickupEnabled;
        this.minOrderAmount = CashSession.money(minOrder == null ? BigDecimal.ZERO : minOrder);
        this.prepMinutes = prepMinutes;
        this.serviceFee = CashSession.money(serviceFee == null ? BigDecimal.ZERO : serviceFee);
        this.stockDeductOn = deductOn == null ? StockDeductOn.DELIVER : deductOn;
        this.requireAdult = requireAdult;
        this.storefrontTheme = storefrontTheme == null ? StorefrontTheme.LIGHT : storefrontTheme;
        touch();
    }

    /** Liga ou desliga o cardápio público além do horário cadastrado. */
    public void setAcceptingOrders(boolean acceptingOrders) {
        this.acceptingOrders = acceptingOrders;
        touch();
    }
}
