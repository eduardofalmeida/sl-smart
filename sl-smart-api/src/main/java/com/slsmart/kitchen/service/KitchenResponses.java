package com.slsmart.kitchen.service;

import com.slsmart.kitchen.domain.KitchenItemStatus;
import com.slsmart.kitchen.domain.KitchenStation;
import com.slsmart.kitchen.domain.KitchenTicket;
import com.slsmart.kitchen.domain.KitchenTicketItem;
import com.slsmart.kitchen.dto.KitchenStationResponse;
import com.slsmart.kitchen.dto.KitchenTicketResponse;
import java.time.Instant;

final class KitchenResponses {

    private KitchenResponses() {
    }

    static KitchenStationResponse station(KitchenStation station) {
        return new KitchenStationResponse(station.getId(), station.getStoreId(), station.getName(), station.getCode(),
                station.getAlertAfterMinutes(), station.getSortOrder(), station.isActive(), station.getVersion());
    }

    static KitchenTicketResponse ticket(KitchenTicket ticket, KitchenStation station, String tabNumber,
                                        String tableName, Instant now) {
        boolean overdue = ticket.getItems().stream().anyMatch(item -> item.overdue(now, station.getAlertAfterMinutes()));
        boolean alerted = ticket.getItems().stream().anyMatch(KitchenTicketItem::isAlerted);
        KitchenItemStatus status = ticket.boardStatus();
        return new KitchenTicketResponse(ticket.getId(), ticket.getStoreId(), ticket.getStationId(), station.getName(),
                ticket.getTabId(), tabNumber, tableName, ticket.getNumber(), status, overdue, alerted,
                ticket.getCreatedAt(),
                ticket.getItems().stream().map(item -> item(item, now, station.getAlertAfterMinutes())).toList());
    }

    private static KitchenTicketResponse.Item item(KitchenTicketItem item, Instant now, int alertAfter) {
        return new KitchenTicketResponse.Item(item.getId(), item.getTabItemId(), item.getDisplayName(),
                item.getQuantity(), item.getNotes(), item.getAddons(), item.getStatus(), item.isAlerted(),
                item.overdue(now, alertAfter), item.getSentAt(), item.getStartedAt(), item.getReadyAt(),
                item.getDeliveredAt());
    }
}
