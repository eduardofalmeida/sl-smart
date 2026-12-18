package com.slsmart.kitchen.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.when;

import com.slsmart.catalog.service.KitchenRoutingQuery;
import com.slsmart.dining.domain.Tab;
import com.slsmart.dining.domain.TabItem;
import com.slsmart.dining.domain.TabType;
import com.slsmart.dining.service.DiningQuery;
import com.slsmart.kitchen.domain.KitchenItemStatus;
import com.slsmart.kitchen.domain.KitchenStation;
import com.slsmart.kitchen.domain.KitchenTicket;
import com.slsmart.kitchen.repository.KitchenTicketRepository;
import com.slsmart.shared.tenant.CrossTenantGuard;
import com.slsmart.shared.tenant.StoreContext;
import com.slsmart.shared.tenant.TenantContext;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;

@ExtendWith(MockitoExtension.class)
class KitchenTicketServiceTest {

    @Mock
    private KitchenTicketRepository tickets;
    @Mock
    private KitchenStationService stations;
    @Mock
    private DiningQuery dining;
    @Mock
    private KitchenRoutingQuery routing;
    @Mock
    private CrossTenantGuard crossTenantGuard;
    @Mock
    private ApplicationEventPublisher events;

    private KitchenTicketService service;
    private final UUID tenantId = UUID.randomUUID();
    private final UUID storeId = UUID.randomUUID();

    @BeforeEach
    void setUp() {
        service = new KitchenTicketService(tickets, stations, dining, routing, crossTenantGuard, events,
                Clock.fixed(Instant.parse("2026-10-30T15:00:00Z"), ZoneOffset.UTC));
        TenantContext.enterTenant(tenantId);
        StoreContext.set(storeId);
        when(tickets.saveAndFlush(any(KitchenTicket.class))).thenAnswer(inv -> inv.getArgument(0));
        org.mockito.Mockito.lenient().when(tickets.save(any(KitchenTicket.class))).thenAnswer(inv -> inv.getArgument(0));
    }

    @AfterEach
    void tearDown() {
        TenantContext.clear();
        StoreContext.clear();
    }

    @Test
    void openAdvanceFlagAndListHideDelivered() {
        KitchenStation station = new KitchenStation(tenantId, storeId, "Cozinha", "KITCHEN", 15, 0);
        when(stations.defaultStation()).thenReturn(station);
        when(stations.activeByCode()).thenReturn(java.util.Map.of());
        when(routing.stationPreferences(any())).thenReturn(java.util.Map.of());
        when(stations.load(station.getId())).thenReturn(station);
        when(dining.tabNumber(any())).thenReturn("C-1");
        when(dining.tableName(any())).thenReturn("Mesa 1");

        Tab tab = new Tab(tenantId, storeId, TabType.STANDALONE, "C-1", null, UUID.randomUUID(), null, null, null, 1,
                null);
        TabItem item = tab.addItem(UUID.randomUUID(), UUID.randomUUID(), "Prato", BigDecimal.ONE, new BigDecimal("32.00"),
                "sem cebola", true);
        Instant now = Instant.parse("2026-10-30T15:00:00Z");
        item.markSent(now);
        service.openTickets(tab, List.of(item), null, now);

        KitchenTicket ticket = new KitchenTicket(tenantId, storeId, station.getId(), tab.getId(), "K-1");
        ticket.addItem(item.getId(), item.getDisplayName(), item.getQuantity(), item.getNotes(), "bacon", now);
        when(tickets.lockById(ticket.getId())).thenReturn(Optional.of(ticket));
        assertThat(service.advance(ticket.getId(), KitchenItemStatus.PREPARING).status())
                .isEqualTo(KitchenItemStatus.PREPARING);
        assertThat(service.advance(ticket.getId(), KitchenItemStatus.READY).status()).isEqualTo(KitchenItemStatus.READY);

        when(tickets.findByItems_TabItemId(item.getId())).thenReturn(List.of(ticket));
        item.update(new BigDecimal("2"), "sem cebola, extra");
        service.flagChange(item);
        assertThat(ticket.getItems().getFirst().isAlerted()).isTrue();

        when(stations.list()).thenReturn(List.of());
        when(tickets.board(eq(storeId), isNull(), any(), any())).thenReturn(List.of(ticket));
        assertThat(service.list(null)).hasSize(1);
        service.advance(ticket.getId(), KitchenItemStatus.DELIVERED);
        assertThat(service.list(null)).isEmpty();
    }

    @Test
    void groupsItemsInOneTicketPerStationFollowingProductThenCategoryThenDefault() {
        KitchenStation kitchen = new KitchenStation(tenantId, storeId, "Cozinha", "KITCHEN", 15, 0);
        KitchenStation bar = new KitchenStation(tenantId, storeId, "Bar", "BAR", 8, 3);
        KitchenStation grill = new KitchenStation(tenantId, storeId, "Churrasqueira", "GRILL", 20, 1);
        when(stations.activeByCode()).thenReturn(java.util.Map.of("KITCHEN", kitchen, "BAR", bar, "GRILL", grill));
        when(stations.defaultStation()).thenReturn(kitchen);
        UUID dish = UUID.randomUUID();
        UUID drink = UUID.randomUUID();
        UUID steak = UUID.randomUUID();
        UUID dessert = UUID.randomUUID();
        when(routing.stationPreferences(any())).thenReturn(java.util.Map.of(
                dish, List.of(),
                drink, List.of("BAR", "KITCHEN"),
                steak, List.of("PIZZA", "GRILL"),
                dessert, List.of("INEXISTENTE")));
        Tab tab = new Tab(tenantId, storeId, TabType.STANDALONE, "C-2", null, UUID.randomUUID(), null, null, null, 1,
                null);
        TabItem dishItem = tab.addItem(UUID.randomUUID(), dish, "Prato", BigDecimal.ONE, BigDecimal.TEN, null, true);
        TabItem drinkItem = tab.addItem(UUID.randomUUID(), drink, "Caipirinha", BigDecimal.ONE, BigDecimal.TEN, null, true);
        TabItem steakItem = tab.addItem(UUID.randomUUID(), steak, "Picanha", BigDecimal.ONE, BigDecimal.TEN, null, true);
        TabItem dessertItem = tab.addItem(UUID.randomUUID(), dessert, "Pudim", BigDecimal.ONE, BigDecimal.TEN, null, true);
        Instant now = Instant.parse("2026-10-30T15:00:00Z");

        service.openTickets(tab, List.of(dishItem, drinkItem, steakItem, dessertItem), null, now);

        org.mockito.ArgumentCaptor<KitchenTicket> saved = org.mockito.ArgumentCaptor.forClass(KitchenTicket.class);
        org.mockito.Mockito.verify(tickets, org.mockito.Mockito.times(3)).saveAndFlush(saved.capture());
        java.util.Map<UUID, List<String>> names = new java.util.HashMap<>();
        saved.getAllValues().forEach(ticket -> names.put(ticket.getStationId(),
                ticket.getItems().stream().map(row -> row.getDisplayName()).toList()));
        assertThat(names.get(kitchen.getId())).containsExactly("Prato", "Pudim");
        assertThat(names.get(bar.getId())).containsExactly("Caipirinha");
        assertThat(names.get(grill.getId())).containsExactly("Picanha");
        org.mockito.Mockito.verify(stations, org.mockito.Mockito.times(1)).defaultStation();
    }

    @Test
    void explicitStationReceivesEveryItemAndEmptySendDoesNothing() {
        KitchenStation bar = new KitchenStation(tenantId, storeId, "Bar", "BAR", 8, 3);
        when(stations.requireActive(bar.getId())).thenReturn(bar);
        Tab tab = new Tab(tenantId, storeId, TabType.STANDALONE, "C-3", null, UUID.randomUUID(), null, null, null, 1,
                null);
        TabItem first = tab.addItem(UUID.randomUUID(), UUID.randomUUID(), "Prato", BigDecimal.ONE, BigDecimal.TEN, null, true);
        TabItem second = tab.addItem(UUID.randomUUID(), UUID.randomUUID(), "Drink", BigDecimal.ONE, BigDecimal.TEN, null, true);
        Instant now = Instant.parse("2026-10-30T15:00:00Z");

        service.openTickets(tab, List.of(), null, now);
        service.openTickets(tab, List.of(first, second), bar.getId(), now);

        org.mockito.ArgumentCaptor<KitchenTicket> saved = org.mockito.ArgumentCaptor.forClass(KitchenTicket.class);
        org.mockito.Mockito.verify(tickets).saveAndFlush(saved.capture());
        assertThat(saved.getValue().getStationId()).isEqualTo(bar.getId());
        assertThat(saved.getValue().getItems()).hasSize(2);
        org.mockito.Mockito.verifyNoInteractions(routing);
    }
}
