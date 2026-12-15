package com.slsmart.delivery.domain;

import com.slsmart.cash.domain.CashSession;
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
import java.util.Locale;
import java.util.UUID;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.TenantId;

@Entity
@Table(name = "coupon")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Coupon extends AuditableEntity {

    @TenantId
    @Column(name = "tenant_id", nullable = false, updatable = false)
    private UUID tenantId;

    @Column(name = "store_id", nullable = false, updatable = false)
    private UUID storeId;

    @Column(nullable = false)
    private String code;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private CouponKind kind;

    @Column(nullable = false)
    private BigDecimal amount;

    @Column(name = "min_order", nullable = false)
    private BigDecimal minOrder;

    @Column(nullable = false)
    private boolean active;

    @Column(name = "starts_at")
    private Instant startsAt;

    @Column(name = "ends_at")
    private Instant endsAt;

    public Coupon(UUID tenantId, UUID storeId, String code, CouponKind kind, BigDecimal amount, BigDecimal minOrder,
                  boolean active, Instant startsAt, Instant endsAt) {
        this.tenantId = tenantId;
        this.storeId = storeId;
        apply(code, kind, amount, minOrder, active, startsAt, endsAt);
    }

    public void update(String code, CouponKind kind, BigDecimal amount, BigDecimal minOrder, boolean active,
                       Instant startsAt, Instant endsAt) {
        apply(code, kind, amount, minOrder, active, startsAt, endsAt);
        touch();
    }

    public BigDecimal discountOf(BigDecimal subtotal, Instant now) {
        if (!active) {
            throw new BusinessRuleException("Cupom inativo.");
        }
        if (startsAt != null && now.isBefore(startsAt) || endsAt != null && now.isAfter(endsAt)) {
            throw new BusinessRuleException("Cupom fora do período de validade.");
        }
        if (subtotal.compareTo(minOrder) < 0) {
            throw new BusinessRuleException("Pedido abaixo do mínimo do cupom.");
        }
        if (kind == CouponKind.PERCENT) {
            return subtotal.multiply(amount).divide(new BigDecimal("100"), 2, RoundingMode.HALF_UP);
        }
        return amount.min(subtotal).setScale(2, RoundingMode.HALF_UP);
    }

    private void apply(String code, CouponKind kind, BigDecimal amount, BigDecimal minOrder, boolean active,
                       Instant startsAt, Instant endsAt) {
        this.code = code == null ? null : code.trim().toUpperCase(Locale.ROOT);
        this.kind = kind;
        this.amount = CashSession.money(amount);
        this.minOrder = CashSession.money(minOrder == null ? BigDecimal.ZERO : minOrder);
        this.active = active;
        this.startsAt = startsAt;
        this.endsAt = endsAt;
    }
}
