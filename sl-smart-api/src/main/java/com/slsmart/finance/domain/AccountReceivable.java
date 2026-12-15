package com.slsmart.finance.domain;

import com.slsmart.cash.domain.CashSession;
import com.slsmart.shared.domain.AuditableEntity;
import com.slsmart.shared.exception.BusinessRuleException;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.TenantId;

@Entity
@Table(name = "account_receivable")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class AccountReceivable extends AuditableEntity {

    @TenantId
    @Column(name = "tenant_id", nullable = false, updatable = false)
    private UUID tenantId;

    @Column(name = "store_id", nullable = false, updatable = false)
    private UUID storeId;

    @Column(name = "customer_id", nullable = false, updatable = false)
    private UUID customerId;

    @Column(name = "category_id", nullable = false)
    private UUID categoryId;

    @Column(name = "cost_center_id")
    private UUID costCenterId;

    @Column(name = "sale_id", updatable = false)
    private UUID saleId;

    @Column(nullable = false)
    private String description;

    @Column(nullable = false)
    private BigDecimal amount;

    @Column(name = "paid_amount", nullable = false)
    private BigDecimal paidAmount;

    @Column(name = "due_date", nullable = false)
    private LocalDate dueDate;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private AccountStatus status;

    @Column(name = "settled_at")
    private Instant settledAt;

    @Column(name = "reconciled_at")
    private Instant reconciledAt;

    @Column(name = "recurrence_interval_days")
    private Integer recurrenceIntervalDays;

    @Column(name = "attachment_name")
    private String attachmentName;

    private String notes;

    public AccountReceivable(UUID tenantId, UUID storeId, UUID customerId, UUID categoryId, UUID costCenterId,
                             UUID saleId, String description, BigDecimal amount, LocalDate dueDate,
                             Integer recurrenceIntervalDays, String attachmentName, String notes) {
        this.tenantId = tenantId;
        this.storeId = storeId;
        this.customerId = customerId;
        this.categoryId = categoryId;
        this.costCenterId = costCenterId;
        this.saleId = saleId;
        this.description = description;
        this.amount = CashSession.money(amount);
        this.paidAmount = BigDecimal.ZERO.setScale(2);
        this.dueDate = dueDate;
        this.status = AccountStatus.OPEN;
        this.recurrenceIntervalDays = recurrenceIntervalDays;
        this.attachmentName = attachmentName;
        this.notes = notes;
        if (this.amount.signum() <= 0) {
            throw new BusinessRuleException("O valor da conta deve ser positivo.");
        }
    }

    public void settle(BigDecimal paid, Instant at) {
        ensureOpen();
        this.paidAmount = CashSession.money(paid == null ? amount : paid);
        if (paidAmount.compareTo(amount) != 0) {
            throw new BusinessRuleException("A baixa deve ser do valor integral da conta.");
        }
        this.status = AccountStatus.SETTLED;
        this.settledAt = at;
    }

    public void cancel() {
        ensureOpen();
        this.status = AccountStatus.CANCELLED;
    }

    public void reconcile(Instant at) {
        if (status != AccountStatus.SETTLED) {
            throw new BusinessRuleException("Só é possível conciliar conta baixada.");
        }
        this.reconciledAt = at;
    }

    public boolean open() {
        return status == AccountStatus.OPEN;
    }

    private void ensureOpen() {
        if (status != AccountStatus.OPEN) {
            throw new BusinessRuleException("A conta não está em aberto.");
        }
    }
}
