package com.slsmart.kitchen.domain;

import com.slsmart.shared.domain.AuditableEntity;
import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.OneToMany;
import jakarta.persistence.OrderBy;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.TenantId;

@Entity
@Table(name = "kitchen_ticket")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class KitchenTicket extends AuditableEntity {

    @TenantId
    @Column(name = "tenant_id", nullable = false, updatable = false)
    private UUID tenantId;

    @Column(name = "store_id", nullable = false, updatable = false)
    private UUID storeId;

    @Column(name = "station_id", nullable = false, updatable = false)
    private UUID stationId;

    @Column(name = "tab_id", nullable = false, updatable = false)
    private UUID tabId;

    @Column(nullable = false, updatable = false)
    private String number;

    @OneToMany(mappedBy = "ticket", cascade = CascadeType.ALL, orphanRemoval = true)
    @OrderBy("sortOrder")
    private List<KitchenTicketItem> items = new ArrayList<>();

    public KitchenTicket(UUID tenantId, UUID storeId, UUID stationId, UUID tabId, String number) {
        this.tenantId = tenantId;
        this.storeId = storeId;
        this.stationId = stationId;
        this.tabId = tabId;
        this.number = number;
    }

    public KitchenTicketItem addItem(UUID tabItemId, String displayName, BigDecimal quantity, String notes,
                                     String addons, Instant sentAt) {
        KitchenTicketItem item = new KitchenTicketItem(this, tabItemId, displayName, quantity, notes, addons, sentAt,
                items.size());
        items.add(item);
        touch();
        return item;
    }

    public KitchenItemStatus boardStatus() {
        boolean anyNew = false;
        boolean anyPrep = false;
        boolean anyReady = false;
        boolean anyDelivered = false;
        for (KitchenTicketItem item : items) {
            switch (item.getStatus()) {
                case NEW -> anyNew = true;
                case PREPARING -> anyPrep = true;
                case READY -> anyReady = true;
                case DELIVERED -> anyDelivered = true;
                case CANCELLED -> {
                    // ignorado na coluna do painel
                }
            }
        }
        if (anyNew) {
            return KitchenItemStatus.NEW;
        }
        if (anyPrep) {
            return KitchenItemStatus.PREPARING;
        }
        if (anyReady) {
            return KitchenItemStatus.READY;
        }
        if (anyDelivered) {
            return KitchenItemStatus.DELIVERED;
        }
        return KitchenItemStatus.CANCELLED;
    }
}
