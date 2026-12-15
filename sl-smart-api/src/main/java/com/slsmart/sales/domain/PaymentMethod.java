package com.slsmart.sales.domain;

import com.slsmart.shared.domain.AuditableEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;
import java.util.UUID;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.TenantId;

/** Forma de pagamento da empresa. */
@Entity
@Table(name = "payment_method")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class PaymentMethod extends AuditableEntity {

    @TenantId
    @Column(name = "tenant_id", nullable = false, updatable = false)
    private UUID tenantId;

    @Column(nullable = false)
    private String name;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private PaymentKind kind;

    @Column(name = "opens_drawer", nullable = false)
    private boolean opensDrawer;

    @Column(name = "requires_confirmation", nullable = false)
    private boolean requiresConfirmation;

    @Column(nullable = false)
    private boolean active;

    @Column(name = "sort_order", nullable = false)
    private int sortOrder;

    public PaymentMethod(UUID tenantId, String name, PaymentKind kind, boolean opensDrawer,
                         boolean requiresConfirmation, int sortOrder) {
        this.tenantId = tenantId;
        this.active = true;
        update(name, kind, opensDrawer, requiresConfirmation, sortOrder);
    }

    public void update(String name, PaymentKind kind, boolean opensDrawer, boolean requiresConfirmation, int sortOrder) {
        this.name = name;
        this.kind = kind;
        this.opensDrawer = opensDrawer;
        this.requiresConfirmation = requiresConfirmation;
        this.sortOrder = sortOrder;
    }

    public void moveTo(int sortOrder) {
        this.sortOrder = sortOrder;
    }

    public void activate() {
        this.active = true;
    }

    public void deactivate() {
        this.active = false;
    }
}
