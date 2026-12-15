package com.slsmart.kitchen.domain;

import com.slsmart.shared.exception.BusinessRuleException;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.TenantId;

@Entity
@Table(name = "kitchen_ticket_item")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class KitchenTicketItem {

    @Id
    private UUID id;

    @TenantId
    @Column(name = "tenant_id", nullable = false, updatable = false)
    private UUID tenantId;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "ticket_id", nullable = false, updatable = false)
    private KitchenTicket ticket;

    @Column(name = "tab_item_id", nullable = false, updatable = false)
    private UUID tabItemId;

    @Column(name = "display_name", nullable = false)
    private String displayName;

    @Column(nullable = false)
    private BigDecimal quantity;

    private String notes;

    private String addons;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private KitchenItemStatus status;

    @Column(nullable = false)
    private boolean alerted;

    @Column(name = "sent_at", nullable = false)
    private Instant sentAt;

    @Column(name = "started_at")
    private Instant startedAt;

    @Column(name = "ready_at")
    private Instant readyAt;

    @Column(name = "delivered_at")
    private Instant deliveredAt;

    @Column(name = "sort_order", nullable = false)
    private int sortOrder;

    KitchenTicketItem(KitchenTicket ticket, UUID tabItemId, String displayName, BigDecimal quantity, String notes,
                      String addons, Instant sentAt, int sortOrder) {
        this.id = UUID.randomUUID();
        this.tenantId = ticket.getTenantId();
        this.ticket = ticket;
        this.tabItemId = tabItemId;
        this.displayName = displayName;
        this.quantity = quantity;
        this.notes = notes;
        this.addons = addons;
        this.status = KitchenItemStatus.NEW;
        this.alerted = false;
        this.sentAt = sentAt;
        this.sortOrder = sortOrder;
    }

    public void advance(KitchenItemStatus next, Instant at) {
        if (status == KitchenItemStatus.CANCELLED) {
            throw new BusinessRuleException("Item cancelado não avança no KDS.");
        }
        if (!allowed(next)) {
            throw new BusinessRuleException("Transição de \"" + status + "\" para \"" + next + "\" não é permitida.");
        }
        this.status = next;
        if (next == KitchenItemStatus.PREPARING && startedAt == null) {
            this.startedAt = at;
        }
        if (next == KitchenItemStatus.READY) {
            this.readyAt = at;
        }
        if (next == KitchenItemStatus.DELIVERED) {
            this.deliveredAt = at;
        }
    }

    public void flagChange(String notes, String addons, BigDecimal quantity) {
        if (status == KitchenItemStatus.CANCELLED || status == KitchenItemStatus.DELIVERED) {
            return;
        }
        this.notes = notes;
        this.addons = addons;
        this.quantity = quantity;
        this.alerted = true;
    }

    public void cancel() {
        this.status = KitchenItemStatus.CANCELLED;
        this.alerted = true;
    }

    public boolean overdue(Instant now, int alertAfterMinutes) {
        if (status == KitchenItemStatus.READY || status == KitchenItemStatus.DELIVERED
                || status == KitchenItemStatus.CANCELLED) {
            return false;
        }
        return now.isAfter(sentAt.plusSeconds(alertAfterMinutes * 60L));
    }

    private boolean allowed(KitchenItemStatus next) {
        return switch (status) {
            case NEW -> next == KitchenItemStatus.PREPARING || next == KitchenItemStatus.READY;
            case PREPARING -> next == KitchenItemStatus.READY;
            case READY -> next == KitchenItemStatus.DELIVERED;
            default -> false;
        };
    }
}
