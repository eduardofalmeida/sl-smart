package com.slsmart.cash.domain;

import com.slsmart.shared.domain.AuditableEntity;
import com.slsmart.shared.exception.BusinessRuleException;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.util.UUID;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.TenantId;

/** Turno de um terminal: abertura com fundo, movimentos e fechamento cego. */
@Entity
@Table(name = "cash_session")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class CashSession extends AuditableEntity {

    public static final int MONEY_SCALE = 2;

    @TenantId
    @Column(name = "tenant_id", nullable = false, updatable = false)
    private UUID tenantId;

    @Column(name = "store_id", nullable = false, updatable = false)
    private UUID storeId;

    @Column(name = "register_id", nullable = false, updatable = false)
    private UUID registerId;

    @Column(name = "opened_by", nullable = false, updatable = false)
    private UUID openedBy;

    @Column(name = "opened_at", nullable = false, updatable = false)
    private Instant openedAt;

    @Column(name = "closed_at")
    private Instant closedAt;

    @Column(name = "closed_by")
    private UUID closedBy;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private CashSessionStatus status;

    @Column(name = "opening_fund", nullable = false)
    private BigDecimal openingFund;

    @Column(name = "expected_cash", nullable = false)
    private BigDecimal expectedCash;

    @Column(name = "counted_cash")
    private BigDecimal countedCash;

    private BigDecimal difference;

    private String notes;

    public CashSession(UUID tenantId, UUID storeId, UUID registerId, UUID openedBy, Instant openedAt,
                       BigDecimal openingFund) {
        this.tenantId = tenantId;
        this.storeId = storeId;
        this.registerId = registerId;
        this.openedBy = openedBy;
        this.openedAt = openedAt;
        this.status = CashSessionStatus.OPEN;
        this.openingFund = money(openingFund);
        this.expectedCash = this.openingFund;
    }

    public boolean isOpen() {
        return status == CashSessionStatus.OPEN;
    }

    public void apply(CashMovementType type, BigDecimal amount) {
        ensureOpen();
        BigDecimal value = money(amount);
        expectedCash = type.credit() ? expectedCash.add(value) : expectedCash.subtract(value);
        if (expectedCash.signum() < 0) {
            throw new BusinessRuleException("O valor deixaria o caixa negativo.");
        }
    }

    public void close(BigDecimal counted, Instant at, UUID closedBy) {
        ensureOpen();
        this.countedCash = money(counted);
        this.difference = countedCash.subtract(expectedCash);
        this.closedAt = at;
        this.closedBy = closedBy;
        this.status = CashSessionStatus.CLOSED;
    }

    public void reopen(String notes, Instant at) {
        if (status != CashSessionStatus.CLOSED) {
            throw new BusinessRuleException("Somente um caixa fechado pode ser reaberto.");
        }
        this.status = CashSessionStatus.OPEN;
        this.closedAt = null;
        this.closedBy = null;
        this.countedCash = null;
        this.difference = null;
        this.notes = notes;
        touch();
    }

    public void ensureOpen() {
        if (!isOpen()) {
            throw new BusinessRuleException("O caixa está fechado. Abra um turno para continuar.");
        }
    }

    public static BigDecimal money(BigDecimal value) {
        return value.setScale(MONEY_SCALE, RoundingMode.HALF_UP);
    }
}
