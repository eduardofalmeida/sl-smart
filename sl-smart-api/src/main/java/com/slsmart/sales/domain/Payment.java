package com.slsmart.sales.domain;

import com.slsmart.cash.domain.CashSession;
import com.slsmart.shared.domain.AuditableEntity;
import com.slsmart.shared.exception.BusinessRuleException;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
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
@Table(name = "payment")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Payment extends AuditableEntity {

    @TenantId
    @Column(name = "tenant_id", nullable = false, updatable = false)
    private UUID tenantId;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "sale_id", nullable = false, updatable = false)
    private Sale sale;

    @Column(name = "payment_method_id", nullable = false, updatable = false)
    private UUID paymentMethodId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, updatable = false)
    private PaymentKind kind;

    @Column(nullable = false)
    private BigDecimal amount;

    @Column(name = "received_amount")
    private BigDecimal receivedAmount;

    @Column(name = "change_amount", nullable = false)
    private BigDecimal changeAmount;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private PaymentStatus status;

    @Column(name = "external_ref")
    private String externalRef;

    @Column(name = "psp_provider")
    private String pspProvider;

    Payment(Sale sale, PaymentMethod method, BigDecimal amount, BigDecimal receivedAmount) {
        this.tenantId = sale.getTenantId();
        this.sale = sale;
        this.paymentMethodId = method.getId();
        this.kind = method.getKind();
        this.amount = CashSession.money(amount);
        if (kind == PaymentKind.CASH) {
            BigDecimal received = receivedAmount == null ? this.amount : CashSession.money(receivedAmount);
            if (received.compareTo(this.amount) < 0) {
                throw new BusinessRuleException("O valor recebido em dinheiro deve cobrir o pagamento.");
            }
            this.receivedAmount = received;
            this.changeAmount = received.subtract(this.amount);
        } else {
            this.receivedAmount = null;
            this.changeAmount = BigDecimal.ZERO.setScale(2);
        }
        this.status = method.isRequiresConfirmation() ? PaymentStatus.PENDING : PaymentStatus.CONFIRMED;
    }

    public void confirm() {
        if (status != PaymentStatus.PENDING) {
            throw new BusinessRuleException("Este pagamento não está pendente.");
        }
        this.status = PaymentStatus.CONFIRMED;
    }

    public void assignExternalRef(String provider, String externalRef) {
        this.pspProvider = provider;
        this.externalRef = externalRef;
    }

    public void cancel() {
        this.status = PaymentStatus.CANCELLED;
    }

    public boolean confirmed() {
        return status == PaymentStatus.CONFIRMED;
    }
}
