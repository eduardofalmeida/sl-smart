package com.slsmart.tenant.domain;

import com.slsmart.shared.domain.Address;
import com.slsmart.shared.domain.AuditableEntity;
import com.slsmart.shared.exception.BusinessRuleException;
import jakarta.persistence.Column;
import jakarta.persistence.Embedded;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;
import java.security.SecureRandom;
import java.util.HexFormat;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

/** Empresa contratante. Isolada no banco por Row Level Security sobre o próprio {@code id}. */
@Entity
@Table(name = "tenant")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Tenant extends AuditableEntity {

    @Column(name = "legal_name", nullable = false)
    private String legalName;

    @Column(name = "trade_name", nullable = false)
    private String tradeName;

    @Column(nullable = false, updatable = false)
    private String document;

    private String email;

    private String phone;

    @Embedded
    private Address address;

    @Column(nullable = false)
    private String timezone;

    @Column(nullable = false)
    private String locale;

    @Column(nullable = false)
    private String currency;

    @Column(name = "loyalty_enabled", nullable = false)
    private boolean loyaltyEnabled;

    @Column(name = "loyalty_reais_per_point", nullable = false)
    private int loyaltyReaisPerPoint;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private TenantStatus status;

    @Column(name = "payment_webhook_secret", nullable = false, updatable = false)
    private String paymentWebhookSecret;

    @Column(name = "billing_webhook_secret", nullable = false, updatable = false)
    private String billingWebhookSecret;

    @Column(name = "marketplace_webhook_secret", nullable = false, updatable = false)
    private String marketplaceWebhookSecret;

    public Tenant(String legalName, String tradeName, String document, String timezone) {
        this.legalName = legalName;
        this.tradeName = tradeName;
        this.document = document;
        this.timezone = timezone;
        this.locale = "pt-BR";
        this.currency = "BRL";
        this.loyaltyEnabled = false;
        this.loyaltyReaisPerPoint = 1;
        this.status = TenantStatus.ACTIVE;
        this.paymentWebhookSecret = randomSecret();
        this.billingWebhookSecret = randomSecret();
        this.marketplaceWebhookSecret = randomSecret();
    }

    private static String randomSecret() {
        byte[] bytes = new byte[32];
        new SecureRandom().nextBytes(bytes);
        return HexFormat.of().formatHex(bytes);
    }

    public void configureLoyalty(boolean enabled, int reaisPerPoint) {
        if (reaisPerPoint < 1 || reaisPerPoint > 1000) {
            throw new BusinessRuleException("Cada ponto vale de R$ 1 a R$ 1.000.");
        }
        this.loyaltyEnabled = enabled;
        this.loyaltyReaisPerPoint = reaisPerPoint;
    }

    public void updateProfile(String legalName, String tradeName, String email, String phone, Address address,
                              String timezone) {
        this.legalName = legalName;
        this.tradeName = tradeName;
        this.email = email;
        this.phone = phone;
        this.address = address;
        this.timezone = timezone;
    }

    public boolean isActive() {
        return status == TenantStatus.ACTIVE;
    }

    public void suspend() {
        this.status = TenantStatus.SUSPENDED;
    }

    public void activate() {
        this.status = TenantStatus.ACTIVE;
    }
}
