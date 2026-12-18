package com.slsmart.kitchen.service;

import com.slsmart.dining.domain.Tab;
import com.slsmart.dining.domain.TabItem;
import com.slsmart.dining.domain.TabItemAddon;
import com.slsmart.dining.domain.TabItemStatus;
import com.slsmart.dining.service.DiningQuery;
import com.slsmart.inventory.domain.DocumentNumbers;
import com.slsmart.kitchen.domain.KitchenItemStatus;
import com.slsmart.catalog.service.KitchenRoutingQuery;
import com.slsmart.kitchen.domain.KitchenStation;
import com.slsmart.kitchen.domain.KitchenTicket;
import com.slsmart.kitchen.domain.KitchenTicketItem;
import com.slsmart.kitchen.dto.KitchenTicketResponse;
import com.slsmart.kitchen.repository.KitchenTicketRepository;
import com.slsmart.realtime.KitchenItemUpdatedEvent;
import com.slsmart.realtime.StoreRealtimeEvent;
import com.slsmart.shared.audit.AuditActions;
import com.slsmart.shared.audit.AuditEvent;
import com.slsmart.shared.exception.BusinessRuleException;
import com.slsmart.shared.tenant.CrossTenantGuard;
import com.slsmart.shared.tenant.StoreContext;
import com.slsmart.shared.tenant.TenantContext;
import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.data.domain.PageRequest;
import java.util.stream.Collectors;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class KitchenTicketService {

    static final String ENTITY = "KITCHEN_TICKET";
    static final String RESOURCE = "Ticket de cozinha";

    private final KitchenTicketRepository tickets;
    private final KitchenStationService stations;
    private final DiningQuery dining;
    private final KitchenRoutingQuery routing;
    private final CrossTenantGuard crossTenantGuard;
    private final ApplicationEventPublisher events;
    private final Clock clock;

    public KitchenTicketService(KitchenTicketRepository tickets, KitchenStationService stations, DiningQuery dining,
                                KitchenRoutingQuery routing, CrossTenantGuard crossTenantGuard,
                                ApplicationEventPublisher events, Clock clock) {
        this.tickets = tickets;
        this.stations = stations;
        this.dining = dining;
        this.routing = routing;
        this.crossTenantGuard = crossTenantGuard;
        this.events = events;
        this.clock = clock;
    }

    @Transactional(readOnly = true)
    public List<KitchenTicketResponse> list(UUID stationId) {
        UUID storeId = StoreContext.requireStoreId();
        stations.list();
        Instant now = clock.instant();
        List<KitchenTicket> rows = tickets.board(storeId, stationId,
                List.of(KitchenItemStatus.NEW, KitchenItemStatus.PREPARING, KitchenItemStatus.READY),
                PageRequest.of(0, 200));
        return rows.stream()
                .filter(ticket -> ticket.boardStatus() != KitchenItemStatus.DELIVERED
                        && ticket.boardStatus() != KitchenItemStatus.CANCELLED)
                .map(ticket -> toResponse(ticket, now))
                .toList();
    }

    /**
     * Abre um ticket por estação (D-122). Com {@code stationId}, todos os itens vão para ela; sem ele, cada item
     * segue o código do produto, da categoria ou da categoria pai e, sem estação ativa, a estação padrão da loja.
     * Comanda, QR da mesa e aceite do delivery passam por aqui.
     */
    @Transactional
    public void openTickets(Tab tab, List<TabItem> items, UUID stationId, Instant sentAt) {
        if (items.isEmpty()) {
            return;
        }
        Map<UUID, List<TabItem>> byStation = new LinkedHashMap<>();
        if (stationId != null) {
            byStation.put(stations.requireActive(stationId).getId(), items);
        } else {
            Map<String, KitchenStation> active = stations.activeByCode();
            Map<UUID, List<String>> preferences = routing.stationPreferences(
                    items.stream().map(TabItem::getProductId).toList());
            KitchenStation fallback = null;
            for (TabItem item : items) {
                KitchenStation target = preferences.getOrDefault(item.getProductId(), List.of()).stream()
                        .map(active::get).filter(java.util.Objects::nonNull).findFirst().orElse(null);
                if (target == null) {
                    fallback = fallback == null ? stations.defaultStation() : fallback;
                    target = fallback;
                }
                byStation.computeIfAbsent(target.getId(), key -> new ArrayList<>()).add(item);
            }
        }
        UUID tenantId = TenantContext.requireTenantId();
        byStation.forEach((station, stationItems) -> {
            KitchenTicket ticket = new KitchenTicket(tenantId, tab.getStoreId(), station, tab.getId(),
                    DocumentNumbers.next("K", clock));
            for (TabItem item : stationItems) {
                ticket.addItem(item.getId(), item.getDisplayName(), item.getQuantity(), item.getNotes(),
                        addonSummary(item), sentAt);
            }
            tickets.saveAndFlush(ticket);
        });
        publishKitchen(tab.getStoreId());
    }

    @Transactional
    public void flagChange(TabItem item) {
        for (KitchenTicket ticket : tickets.findByItems_TabItemId(item.getId())) {
            ticket.getItems().stream().filter(row -> row.getTabItemId().equals(item.getId())).forEach(row ->
                    row.flagChange(item.getNotes(), addonSummary(item), item.getQuantity()));
            tickets.save(ticket);
            publishKitchen(ticket.getStoreId());
        }
    }

    @Transactional
    public void cancelItem(UUID tabItemId) {
        for (KitchenTicket ticket : tickets.findByItems_TabItemId(tabItemId)) {
            ticket.getItems().stream().filter(row -> row.getTabItemId().equals(tabItemId))
                    .forEach(KitchenTicketItem::cancel);
            tickets.save(ticket);
            publishKitchen(ticket.getStoreId());
        }
    }

    @Transactional
    public KitchenTicketResponse advance(UUID ticketId, KitchenItemStatus next) {
        KitchenTicket ticket = lock(ticketId);
        Instant now = clock.instant();
        KitchenItemStatus current = ticket.boardStatus();
        ticket.getItems().stream()
                .filter(item -> item.getStatus() == current)
                .forEach(item -> item.advance(next, now));
        KitchenTicket saved = tickets.saveAndFlush(ticket);
        notifyItems(saved, next);
        events.publishEvent(AuditEvent.of(AuditActions.KITCHEN_TICKET_ADVANCED).entity(ENTITY, ticketId).build());
        publishKitchen(saved.getStoreId());
        return toResponse(saved, now);
    }

    @Transactional
    public KitchenTicketResponse advanceItem(UUID ticketId, UUID itemId, KitchenItemStatus next) {
        KitchenTicket ticket = lock(ticketId);
        Instant now = clock.instant();
        KitchenTicketItem item = ticket.getItems().stream().filter(row -> row.getId().equals(itemId)).findFirst()
                .orElseThrow(() -> new BusinessRuleException("Item do ticket não encontrado."));
        item.advance(next, now);
        KitchenTicket saved = tickets.saveAndFlush(ticket);
        events.publishEvent(new KitchenItemUpdatedEvent(saved.getTabId(), item.getTabItemId(), toTabStatus(next)));
        events.publishEvent(AuditEvent.of(AuditActions.KITCHEN_TICKET_ADVANCED).entity(ENTITY, ticketId).build());
        publishKitchen(saved.getStoreId());
        return toResponse(saved, now);
    }

    private void notifyItems(KitchenTicket ticket, KitchenItemStatus next) {
        TabItemStatus status = toTabStatus(next);
        for (KitchenTicketItem item : ticket.getItems()) {
            if (item.getStatus() == next) {
                events.publishEvent(new KitchenItemUpdatedEvent(ticket.getTabId(), item.getTabItemId(), status));
            }
        }
    }

    private static TabItemStatus toTabStatus(KitchenItemStatus status) {
        return switch (status) {
            case NEW -> TabItemStatus.SENT;
            case PREPARING -> TabItemStatus.PREPARING;
            case READY -> TabItemStatus.READY;
            case DELIVERED -> TabItemStatus.DELIVERED;
            case CANCELLED -> TabItemStatus.CANCELLED;
        };
    }

    private KitchenTicket lock(UUID id) {
        return tickets.lockById(id)
                .filter(item -> item.getStoreId().equals(StoreContext.requireStoreId()))
                .orElseThrow(() -> crossTenantGuard.notFound(ENTITY, id, RESOURCE));
    }

    private KitchenTicketResponse toResponse(KitchenTicket ticket, Instant now) {
        KitchenStation station = stations.load(ticket.getStationId());
        return KitchenResponses.ticket(ticket, station, dining.tabNumber(ticket.getTabId()),
                dining.tableName(ticket.getTabId()), now);
    }

    private void publishKitchen(UUID storeId) {
        events.publishEvent(StoreRealtimeEvent.kitchen(storeId, Map.of("type", "TICKETS")));
    }

    private static String addonSummary(TabItem item) {
        if (item.getAddons().isEmpty()) {
            return null;
        }
        return item.getAddons().stream().map(TabItemAddon::getName).collect(Collectors.joining(", "));
    }
}
