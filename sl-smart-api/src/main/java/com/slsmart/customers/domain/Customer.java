package com.slsmart.customers.domain;

import com.slsmart.cash.domain.CashSession;
import com.slsmart.shared.domain.AuditableEntity;
import com.slsmart.shared.exception.BusinessRuleException;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.TenantId;

@Entity
@Table(name = "customer")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Customer extends AuditableEntity {

    @TenantId
    @Column(name = "tenant_id", nullable = false, updatable = false)
    private UUID tenantId;

    @Column(nullable = false)
    private String name;

    private String document;

    private String email;

    private String phone;

    private String notes;

    @Column(name = "credit_limit", nullable = false)
    private BigDecimal creditLimit;

    @Column(name = "marketing_consent", nullable = false)
    private boolean marketingConsent;

    @Column(name = "consent_at")
    private Instant consentAt;

    @Column(nullable = false)
    private boolean active;

    public Customer(UUID tenantId, String name, String document, String email, String phone, String notes,
                    BigDecimal creditLimit, boolean marketingConsent, Instant now) {
        this.tenantId = tenantId;
        this.active = true;
        this.creditLimit = BigDecimal.ZERO.setScale(2);
        update(name, document, email, phone, notes, creditLimit, marketingConsent, now);
    }

    public void update(String name, String document, String email, String phone, String notes, BigDecimal creditLimit,
                       boolean marketingConsent, Instant now) {
        this.name = name;
        this.document = document;
        this.email = email;
        this.phone = phone;
        this.notes = notes;
        BigDecimal limit = CashSession.money(creditLimit == null ? BigDecimal.ZERO : creditLimit);
        if (limit.signum() < 0) {
            throw new BusinessRuleException("O limite de crédito não pode ser negativo.");
        }
        this.creditLimit = limit;
        if (marketingConsent && !this.marketingConsent) {
            this.consentAt = now;
        }
        if (!marketingConsent) {
            this.consentAt = null;
        }
        this.marketingConsent = marketingConsent;
    }

    public void activate() {
        this.active = true;
    }

    public void deactivate() {
        this.active = false;
    }

    public void anonymize() {
        if (anonymized()) {
            throw new BusinessRuleException("Este cliente já foi anonimizado.");
        }
        this.name = "Cliente anonimizado";
        this.document = null;
        this.email = null;
        this.phone = null;
        this.notes = null;
        this.marketingConsent = false;
        this.consentAt = null;
        this.active = false;
    }

    public boolean anonymized() {
        return "Cliente anonimizado".equals(name) && document == null && email == null && phone == null;
    }
}
