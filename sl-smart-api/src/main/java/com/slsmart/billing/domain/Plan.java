package com.slsmart.billing.domain;

import com.slsmart.cash.domain.CashSession;
import com.slsmart.shared.domain.AuditableEntity;
import com.slsmart.shared.exception.BusinessRuleException;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

/** Catálogo de planos da plataforma (sem tenant). */
@Entity
@Table(name = "plan")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Plan extends AuditableEntity {

    @Column(nullable = false, updatable = false, unique = true)
    private String code;

    @Column(nullable = false)
    private String name;

    private String description;

    @Column(name = "monthly_price", nullable = false)
    private BigDecimal monthlyPrice;

    @Column(name = "yearly_price", nullable = false)
    private BigDecimal yearlyPrice;

    @Column(name = "max_stores", nullable = false)
    private int maxStores;

    @Column(name = "max_users", nullable = false)
    private int maxUsers;

    @Column(name = "delivery_enabled", nullable = false)
    private boolean deliveryEnabled;

    @Column(name = "whatsapp_enabled", nullable = false)
    private boolean whatsappEnabled;

    @Column(name = "finance_enabled", nullable = false)
    private boolean financeEnabled;

    @Column(name = "advanced_reports", nullable = false)
    private boolean advancedReports;

    @Column(nullable = false)
    private boolean active;

    public Plan(String code, String name, String description, BigDecimal monthlyPrice, BigDecimal yearlyPrice,
                int maxStores, int maxUsers, boolean deliveryEnabled, boolean whatsappEnabled, boolean financeEnabled,
                boolean advancedReports) {
        this.code = code;
        apply(name, description, monthlyPrice, yearlyPrice, maxStores, maxUsers, deliveryEnabled, whatsappEnabled,
                financeEnabled, advancedReports, true);
    }

    public void update(String name, String description, BigDecimal monthlyPrice, BigDecimal yearlyPrice,
                       int maxStores, int maxUsers, boolean deliveryEnabled, boolean whatsappEnabled,
                       boolean financeEnabled, boolean advancedReports, boolean active) {
        apply(name, description, monthlyPrice, yearlyPrice, maxStores, maxUsers, deliveryEnabled, whatsappEnabled,
                financeEnabled, advancedReports, active);
    }

    private void apply(String name, String description, BigDecimal monthlyPrice, BigDecimal yearlyPrice,
                       int maxStores, int maxUsers, boolean deliveryEnabled, boolean whatsappEnabled,
                       boolean financeEnabled, boolean advancedReports, boolean active) {
        if (maxStores < 1 || maxUsers < 1) {
            throw new BusinessRuleException("Os limites do plano devem ser pelo menos 1.");
        }
        this.name = name;
        this.description = description;
        this.monthlyPrice = CashSession.money(monthlyPrice);
        this.yearlyPrice = CashSession.money(yearlyPrice);
        if (this.monthlyPrice.signum() < 0 || this.yearlyPrice.signum() < 0) {
            throw new BusinessRuleException("Os preços do plano não podem ser negativos.");
        }
        this.maxStores = maxStores;
        this.maxUsers = maxUsers;
        this.deliveryEnabled = deliveryEnabled;
        this.whatsappEnabled = whatsappEnabled;
        this.financeEnabled = financeEnabled;
        this.advancedReports = advancedReports;
        this.active = active;
    }

    public BigDecimal priceOf(BillingCycle cycle) {
        return cycle == BillingCycle.YEARLY ? yearlyPrice : monthlyPrice;
    }
}
