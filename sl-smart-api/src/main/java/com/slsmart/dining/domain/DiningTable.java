package com.slsmart.dining.domain;

import com.slsmart.shared.domain.AuditableEntity;
import com.slsmart.shared.exception.BusinessRuleException;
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

@Entity
@Table(name = "dining_table")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class DiningTable extends AuditableEntity {

    @TenantId
    @Column(name = "tenant_id", nullable = false, updatable = false)
    private UUID tenantId;

    @Column(name = "store_id", nullable = false, updatable = false)
    private UUID storeId;

    @Column(nullable = false)
    private String name;

    @Column(nullable = false)
    private int seats;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private TableStatus status;

    @Column(name = "pos_x", nullable = false)
    private int posX;

    @Column(name = "pos_y", nullable = false)
    private int posY;

    @Column(nullable = false)
    private boolean active;

    @Column(name = "qr_token", nullable = false, updatable = false, unique = true, length = 16)
    private String qrToken;

    public DiningTable(UUID tenantId, UUID storeId, String name, int seats, int posX, int posY) {
        this.tenantId = tenantId;
        this.storeId = storeId;
        this.name = name;
        this.seats = seats;
        this.posX = posX;
        this.posY = posY;
        this.status = TableStatus.FREE;
        this.active = true;
        this.qrToken = UUID.randomUUID().toString().replace("-", "").substring(0, 16);
    }

    public void update(String name, int seats) {
        this.name = name;
        this.seats = seats;
    }

    public void move(int posX, int posY) {
        this.posX = posX;
        this.posY = posY;
    }

    public void reserve() {
        ensureActive();
        if (status != TableStatus.FREE) {
            throw new BusinessRuleException("Somente mesa livre pode ser reservada.");
        }
        this.status = TableStatus.RESERVED;
    }

    public void unreserve() {
        if (status != TableStatus.RESERVED) {
            throw new BusinessRuleException("A mesa não está reservada.");
        }
        this.status = TableStatus.FREE;
    }

    /** Abrir comanda na mesa: livre, reservada ou já ocupada por outras comandas (D-125). */
    public void ensureCanOpenTab() {
        ensureActive();
    }

    /**
     * Estado derivado das comandas abertas (D-125): sem comandas fica livre (ou segue reservada),
     * com todas em pré-conta aguarda pagamento, senão está ocupada.
     */
    public void syncWithTabs(long openTabs, long awaitingPayment) {
        if (openTabs + awaitingPayment == 0) {
            if (status != TableStatus.RESERVED) {
                this.status = TableStatus.FREE;
            }
            return;
        }
        this.status = openTabs == 0 ? TableStatus.AWAITING_PAYMENT : TableStatus.OCCUPIED;
    }

    public void activate() {
        this.active = true;
    }

    public void deactivate() {
        if (status != TableStatus.FREE) {
            throw new BusinessRuleException("Libere a mesa antes de desativá-la.");
        }
        this.active = false;
    }

    public void ensureActive() {
        if (!active) {
            throw new BusinessRuleException("Esta mesa está desativada.");
        }
    }
}
