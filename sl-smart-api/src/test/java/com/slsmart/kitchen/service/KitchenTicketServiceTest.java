package com.slsmart.kitchen.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.when;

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
    private CrossTenantGuard crossTenantGuard;
    @Mock
    private ApplicationEventPublisher events;

    private KitchenTicketService service;
    private final UUID tenantId = UUID.randomUUID();
    private final UUID storeId = UUID.randomUUID();

    @BeforeEach
    void setUp() {
        service = new KitchenTicketService(tickets, stations, dining, crossTenantGuard, events,
                Clock.fixed(Instant.parse("2026-10-30T15:00:00Z"), ZoneOffset.UTC));
        TenantContext.enterTenant(tenantId);
        StoreContext.set(storeId);
        when(tickets.saveAndFlush(any(KitchenTicket.class))).thenAnswer(inv -> inv.getArgument(0));
        when(tickets.save(any(KitchenTicket.class))).thenAnswer(inv -> inv.getArgument(0));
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
}
