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
import java.util.UUID;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.TenantId;

@Entity
@Table(name = "commission")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Commission extends AuditableEntity {

    @TenantId
    @Column(name = "tenant_id", nullable = false, updatable = false)
    private UUID tenantId;

    @Column(name = "store_id", nullable = false, updatable = false)
    private UUID storeId;

    @Column(name = "sale_id", nullable = false, updatable = false)
    private UUID saleId;

    @Column(name = "operator_id", nullable = false, updatable = false)
    private UUID operatorId;

    @Column(nullable = false)
    private BigDecimal amount;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private AccountStatus status;

    @Column(name = "settled_at")
    private Instant settledAt;

    public Commission(UUID tenantId, UUID storeId, UUID saleId, UUID operatorId, BigDecimal amount) {
        this.tenantId = tenantId;
        this.storeId = storeId;
        this.saleId = saleId;
        this.operatorId = operatorId;
        this.amount = CashSession.money(amount);
        this.status = AccountStatus.OPEN;
        if (this.amount.signum() <= 0) {
            throw new BusinessRuleException("A comissão deve ser positiva.");
        }
    }

    public void settle(Instant at) {
        if (status != AccountStatus.OPEN) {
            throw new BusinessRuleException("A comissão não está em aberto.");
        }
        this.status = AccountStatus.SETTLED;
        this.settledAt = at;
    }

    public void cancel() {
        if (status == AccountStatus.OPEN) {
            this.status = AccountStatus.CANCELLED;
        }
    }
}
