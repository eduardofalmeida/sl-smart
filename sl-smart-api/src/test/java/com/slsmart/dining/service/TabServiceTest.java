package com.slsmart.dining.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.slsmart.catalog.domain.Addon;
import com.slsmart.catalog.domain.AddonGroup;
import com.slsmart.catalog.domain.MeasureUnit;
import com.slsmart.catalog.domain.ProductType;
import com.slsmart.catalog.dto.StoreItem;
import com.slsmart.catalog.service.CatalogPosQuery;
import com.slsmart.dining.domain.DiningTable;
import com.slsmart.dining.domain.Tab;
import com.slsmart.dining.domain.TabItemStatus;
import com.slsmart.dining.domain.TabStatus;
import com.slsmart.dining.domain.TabType;
import com.slsmart.dining.dto.CloseTabRequest;
import com.slsmart.dining.dto.MergeTabRequest;
import com.slsmart.dining.dto.OpenTabRequest;
import com.slsmart.dining.dto.SendToKitchenRequest;
import com.slsmart.dining.dto.SplitTabRequest;
import com.slsmart.dining.dto.TabItemRequest;
import com.slsmart.dining.dto.TabResponse;
import com.slsmart.dining.dto.TransferTabRequest;
import com.slsmart.dining.dto.UpdateTabItemRequest;
import com.slsmart.dining.dto.UpdateTabRequest;
import com.slsmart.dining.repository.TabRepository;
import com.slsmart.kitchen.service.KitchenTicketService;
import com.slsmart.realtime.KitchenItemUpdatedEvent;
import com.slsmart.sales.domain.SaleStatus;
import com.slsmart.sales.dto.SalePaymentRequest;
import com.slsmart.sales.dto.SaleResponse;
import com.slsmart.sales.service.IdempotencyService;
import com.slsmart.sales.service.SaleService;
import com.slsmart.shared.exception.BusinessRuleException;
import com.slsmart.shared.exception.ResourceNotFoundException;
import com.slsmart.shared.security.PrincipalType;
import com.slsmart.shared.security.TokenClaims;
import com.slsmart.shared.tenant.CrossTenantGuard;
import com.slsmart.shared.tenant.StoreContext;
import com.slsmart.shared.tenant.TenantContext;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class TabServiceTest {

    @Mock
    private TabRepository tabs;
    @Mock
    private DiningTableService tables;
    @Mock
    private CatalogPosQuery catalog;
    @Mock
    private KitchenTicketService kitchen;
    @Mock
    private SaleService sales;
    @Mock
    private IdempotencyService idempotency;
    @Mock
    private CrossTenantGuard crossTenantGuard;
    @Mock
    private ApplicationEventPublisher events;

    private TabService service;
    private final UUID tenantId = UUID.randomUUID();
    private final UUID storeId = UUID.randomUUID();
    private final UUID userId = UUID.randomUUID();
    private final Map<UUID, Tab> stored = new HashMap<>();

    @BeforeEach
    void setUp() {
        service = new TabService(tabs, tables, catalog, kitchen, sales, idempotency, crossTenantGuard, events,
                Clock.fixed(Instant.parse("2026-10-30T15:00:00Z"), ZoneOffset.UTC));
        TenantContext.enterTenant(tenantId);
        StoreContext.set(storeId);
        authenticate();
        stored.clear();
        when(tabs.saveAndFlush(any(Tab.class))).thenAnswer(inv -> remember(inv.getArgument(0)));
        when(tabs.save(any(Tab.class))).thenAnswer(inv -> remember(inv.getArgument(0)));
        when(tabs.lockById(any())).thenAnswer(inv -> Optional.ofNullable(stored.get(inv.getArgument(0))));
        when(tabs.findByIdAndStoreId(any(), eq(storeId)))
                .thenAnswer(inv -> Optional.ofNullable(stored.get(inv.getArgument(0))));
        when(crossTenantGuard.notFound(any(), any(), any())).thenReturn(new ResourceNotFoundException("Comanda"));
        when(idempotency.run(any(), any(), eq(TabResponse.class), any(), any(), any())).thenAnswer(invocation -> {
            java.util.function.Supplier<?> action = invocation.getArgument(5);
            return action.get();
        });
    }

    @AfterEach
    void tearDown() {
        TenantContext.clear();
        StoreContext.clear();
        SecurityContextHolder.clearContext();
    }

    @Test
    void openTableStandaloneAndRejectsDelivery() {
        assertThatThrownBy(() -> service.open(new OpenTabRequest(TabType.DELIVERY, null, null, null, 1, null)))
                .isInstanceOf(BusinessRuleException.class);
        assertThatThrownBy(() -> service.open(new OpenTabRequest(TabType.TABLE, null, null, null, 2, null)))
                .isInstanceOf(BusinessRuleException.class);
        assertThatThrownBy(() -> service.open(new OpenTabRequest(TabType.NOMINAL, null, null, null, 1, null)))
                .isInstanceOf(BusinessRuleException.class);
        assertThatThrownBy(() -> service.open(new OpenTabRequest(TabType.ID_CARD, null, null, null, 1, null)))
                .isInstanceOf(BusinessRuleException.class);

        DiningTable table = new DiningTable(tenantId, storeId, "Mesa 1", 4, 0, 0);
        when(tables.lock(table.getId())).thenReturn(table);
        when(tables.load(table.getId())).thenReturn(table);
        assertThat(service.open(new OpenTabRequest(TabType.TABLE, table.getId(), null, null, 2, "obs")).type())
                .isEqualTo(TabType.TABLE);

        assertThat(service.open(new OpenTabRequest(TabType.STANDALONE, null, null, null, 1, null)).qrToken()).isNull();
        assertThat(service.open(new OpenTabRequest(TabType.QR_CODE, null, null, null, 1, null)).qrToken()).isNotBlank();
        assertThat(service.open(new OpenTabRequest(TabType.NOMINAL, null, "Ana", null, 1, null)).guestName())
                .isEqualTo("Ana");
        assertThat(service.open(new OpenTabRequest(TabType.ID_CARD, null, null, "CART-9", 1, null)).cardCode())
                .isEqualTo("CART-9");
    }

    @Test
    void lifecycleAddonsSplitMergeCloseAndKitchenSync() {
        DiningTable origin = occupied("Mesa 1");
        DiningTable target = new DiningTable(tenantId, storeId, "Mesa 2", 4, 80, 0);
        when(tables.lock(origin.getId())).thenReturn(origin);
        when(tables.load(origin.getId())).thenReturn(origin);
        when(tables.lock(target.getId())).thenReturn(target);
        when(tables.load(target.getId())).thenReturn(target);

        Tab tableTab = persisted(service.open(new OpenTabRequest(TabType.TABLE, origin.getId(), null, null, 2, "obs")));
        Tab source = persisted(service.open(new OpenTabRequest(TabType.STANDALONE, null, null, null, 1, null)));
        when(tabs.findByStoreId(eq(storeId), any())).thenReturn(new PageImpl<>(List.of(tableTab)));
        when(tabs.findByStoreIdAndStatus(eq(storeId), eq(TabStatus.OPEN), any()))
                .thenReturn(new PageImpl<>(List.of(tableTab)));
        assertThat(service.list(null, PageRequest.of(0, 20)).content()).hasSize(1);
        assertThat(service.list(TabStatus.OPEN, PageRequest.of(0, 20)).content()).hasSize(1);
        assertThat(service.get(tableTab.getId()).number()).isEqualTo(tableTab.getNumber());

        UUID dish = UUID.randomUUID();
        UUID drink = UUID.randomUUID();
        AddonGroup group = new AddonGroup(tenantId, "Ponto", null, 1, 1);
        Addon rare = group.addOption("Mal passado", BigDecimal.ZERO, true, 0);
        when(catalog.requireSellable(dish)).thenReturn(priced(dish, "Picanha", true, List.of(group)));
        when(catalog.requireSellable(drink)).thenReturn(priced(drink, "Pilsen", false, List.of()));
        when(catalog.requireAddon(group, rare.getId())).thenReturn(rare);

        Tab addonErrors = persisted(service.open(new OpenTabRequest(TabType.STANDALONE, null, null, null, 1, null)));
        assertThatThrownBy(() -> service.addItem(addonErrors.getId(), item(dish, List.of())))
                .isInstanceOf(BusinessRuleException.class);
        assertThatThrownBy(() -> service.addItem(addonErrors.getId(), item(dish, List.of(UUID.randomUUID()))))
                .isInstanceOf(BusinessRuleException.class);
        assertThatThrownBy(() -> service.addItem(addonErrors.getId(), item(dish, List.of(rare.getId(), rare.getId()))))
                .isInstanceOf(BusinessRuleException.class);
        assertThat(service.addItem(tableTab.getId(), item(dish, List.of(rare.getId()))).items()).hasSize(1);
        assertThat(service.addItem(tableTab.getId(), item(drink, null)).items()).hasSize(2);
        assertThat(service.addItem(source.getId(), item(drink, null)).items()).hasSize(1);

        assertThatThrownBy(() -> service.update(tableTab.getId(), new UpdateTabRequest(3, "Ana", "sem gelo", "123")))
                .isInstanceOf(BusinessRuleException.class);
        assertThat(service.update(tableTab.getId(), new UpdateTabRequest(3, "Ana", "sem gelo", "11122233344"))
                .customerDocument()).isEqualTo("11122233344");

        UUID dishItem = tableTab.getItems().getFirst().getId();
        UUID drinkItem = tableTab.getItems().get(1).getId();
        assertThatThrownBy(() -> service.sendToKitchen(tableTab.getId(), new SendToKitchenRequest(List.of(drinkItem), null)))
                .isInstanceOf(BusinessRuleException.class);
        assertThat(service.sendToKitchen(tableTab.getId(), new SendToKitchenRequest(List.of(dishItem), null))
                .items().getFirst().status()).isEqualTo(TabItemStatus.SENT);
        assertThat(service.updateItem(tableTab.getId(), dishItem, new UpdateTabItemRequest(new BigDecimal("1"), "ao ponto"))
                .items().getFirst().alerted()).isTrue();
        verify(kitchen).flagChange(any());
        assertThat(service.cancelItem(tableTab.getId(), drinkItem).items().get(1).status()).isEqualTo(TabItemStatus.CANCELLED);

        Tab extra = persisted(service.open(new OpenTabRequest(TabType.STANDALONE, null, null, null, 1, null)));
        service.addItem(extra.getId(), item(dish, List.of(rare.getId())));
        UUID extraItem = extra.getItems().getFirst().getId();
        service.sendToKitchen(extra.getId(), new SendToKitchenRequest(List.of(extraItem), null));
        assertThat(service.cancelItem(extra.getId(), extraItem).items().getFirst().status())
                .isEqualTo(TabItemStatus.CANCELLED);
        verify(kitchen).cancelItem(extraItem);

        Tab checkTab = persisted(service.open(new OpenTabRequest(TabType.STANDALONE, null, null, null, 1, null)));
        service.addItem(checkTab.getId(), item(drink, null));
        assertThat(service.requestCheck(checkTab.getId()).status()).isEqualTo(TabStatus.AWAITING_PAYMENT);
        assertThat(service.resume(checkTab.getId()).status()).isEqualTo(TabStatus.OPEN);

        service.addItem(tableTab.getId(), item(drink, null));
        assertThat(service.requestCheck(tableTab.getId()).status()).isEqualTo(TabStatus.AWAITING_PAYMENT);
        assertThat(service.resume(tableTab.getId()).status()).isEqualTo(TabStatus.OPEN);
        assertThat(service.transfer(tableTab.getId(), new TransferTabRequest(target.getId())).tableId())
                .isEqualTo(target.getId());

        assertThatThrownBy(() -> service.merge(tableTab.getId(), new MergeTabRequest(tableTab.getId())))
                .isInstanceOf(BusinessRuleException.class);
        Tab empty = persisted(service.open(new OpenTabRequest(TabType.STANDALONE, null, null, null, 1, null)));
        assertThatThrownBy(() -> service.merge(tableTab.getId(), new MergeTabRequest(empty.getId())))
                .isInstanceOf(BusinessRuleException.class);
        assertThat(service.merge(tableTab.getId(), new MergeTabRequest(source.getId())).items().size())
                .isGreaterThanOrEqualTo(2);
        assertThat(source.getStatus()).isEqualTo(TabStatus.CLOSED);

        assertThatThrownBy(() -> service.split(tableTab.getId(), new SplitTabRequest(List.of(UUID.randomUUID()))))
                .isInstanceOf(BusinessRuleException.class);
        List<UUID> all = tableTab.getItems().stream().map(item -> item.getId()).toList();
        assertThatThrownBy(() -> service.split(tableTab.getId(), new SplitTabRequest(all)))
                .isInstanceOf(BusinessRuleException.class);
        UUID moving = tableTab.getItems().getLast().getId();
        TabResponse split = service.split(tableTab.getId(), new SplitTabRequest(List.of(moving)));
        persisted(split);
        assertThat(split.items()).hasSize(1);

        TabResponse replay = new TabResponse(tableTab.getId(), storeId, TabType.TABLE, TabStatus.CLOSED, "C-x",
                target.getId(), "Mesa 2", userId, null, null, null, 1, null, null, BigDecimal.ZERO, BigDecimal.ZERO,
                BigDecimal.ZERO, BigDecimal.ZERO, List.of(), null, Instant.parse("2026-10-30T15:00:00Z"),
                Instant.parse("2026-10-30T15:00:00Z"), Instant.parse("2026-10-30T15:00:00Z"), 0L);
        when(idempotency.run(eq("k1"), any(), eq(TabResponse.class), any(), any(), any())).thenReturn(replay);
        assertThat(service.close(tableTab.getId(), close(null), "k1").id()).isEqualTo(tableTab.getId());

        Tab billed = persisted(service.open(new OpenTabRequest(TabType.STANDALONE, null, null, null, 1, null)));
        assertThatThrownBy(() -> service.close(billed.getId(), close(null), "empty"))
                .isInstanceOf(BusinessRuleException.class);
        service.addItem(billed.getId(), item(drink, null));
        service.addItem(billed.getId(), item(drink, null));
        UUID first = billed.getItems().getFirst().getId();
        UUID second = billed.getItems().get(1).getId();
        assertThatThrownBy(() -> service.close(billed.getId(), close(List.of(UUID.randomUUID())), "bad"))
                .isInstanceOf(BusinessRuleException.class);
        stubSale();
        assertThat(service.close(billed.getId(), close(List.of(first)), "k2").status()).isEqualTo(TabStatus.OPEN);
        service.requestCheck(billed.getId());
        assertThat(service.close(billed.getId(), close(List.of(second)), "k3").status()).isEqualTo(TabStatus.CLOSED);

        Tab cancel = persisted(service.open(new OpenTabRequest(TabType.TABLE, origin.getId(), null, null, 1, null)));
        service.addItem(cancel.getId(), item(dish, List.of(rare.getId())));
        UUID sent = cancel.getItems().getFirst().getId();
        service.sendToKitchen(cancel.getId(), new SendToKitchenRequest(List.of(sent), null));
        assertThat(service.cancel(cancel.getId()).status()).isEqualTo(TabStatus.CANCELLED);
        verify(kitchen).cancelItem(sent);

        service.onKitchenItemUpdated(new KitchenItemUpdatedEvent(tableTab.getId(), dishItem, TabItemStatus.READY));
        assertThat(tableTab.getItems().getFirst().getStatus()).isEqualTo(TabItemStatus.READY);
        service.onKitchenItemUpdated(new KitchenItemUpdatedEvent(UUID.randomUUID(), UUID.randomUUID(), TabItemStatus.READY));

        assertThatThrownBy(() -> service.get(UUID.randomUUID())).isInstanceOf(ResourceNotFoundException.class);
        assertThatThrownBy(() -> service.update(UUID.randomUUID(), new UpdateTabRequest(1, null, null, null)))
                .isInstanceOf(ResourceNotFoundException.class);
    }

    private Tab remember(Tab tab) {
        stored.put(tab.getId(), tab);
        return tab;
    }

    private void stubSale() {
        Instant now = Instant.parse("2026-10-30T15:00:00Z");
        SaleResponse sale = new SaleResponse(UUID.randomUUID(), storeId, UUID.randomUUID(), null, "V-1",
                SaleStatus.COMPLETED, userId, null, null, null, new BigDecimal("8.90"), BigDecimal.ZERO, BigDecimal.ZERO,
                new BigDecimal("8.90"), BigDecimal.ZERO, true, null, null, List.of(), List.of(), now, now, 0L);
        when(sales.completeFromTab(any(), any(), any(), any(), any(), any(), any(), any(), any())).thenReturn(sale);
    }

    private Tab persisted(TabResponse response) {
        return stored.get(response.id());
    }

    private DiningTable occupied(String name) {
        return new DiningTable(tenantId, storeId, name, 4, 0, 0);
    }

    private TabItemRequest item(UUID variantId, List<UUID> addons) {
        return new TabItemRequest(variantId, BigDecimal.ONE, null, addons);
    }

    private CloseTabRequest close(List<UUID> itemIds) {
        return new CloseTabRequest(itemIds, null, null, null, null, null,
                List.of(new SalePaymentRequest(UUID.randomUUID(), new BigDecimal("8.90"), new BigDecimal("10.00"))),
                null);
    }

    private CatalogPosQuery.PricedLine priced(UUID variantId, String name, boolean kitchen, List<AddonGroup> groups) {
        StoreItem item = new StoreItem(variantId, UUID.randomUUID(), name, null, name, null, List.of(), null, null,
                ProductType.STANDARD, MeasureUnit.UN, false, kitchen, new BigDecimal("8.90"), new BigDecimal("8.90"),
                new BigDecimal("8.90"), null, null);
        return new CatalogPosQuery.PricedLine(item, null, groups);
    }

    private void authenticate() {
        Jwt jwt = Jwt.withTokenValue("token")
                .header("alg", "none")
                .subject(userId.toString())
                .claim(TokenClaims.PRINCIPAL_TYPE, PrincipalType.USER.name())
                .claim(TokenClaims.TENANT_ID, tenantId.toString())
                .claim(TokenClaims.ROLES, List.of("WAITER"))
                .claim(TokenClaims.PERMISSIONS, List.of("TAB_MANAGE"))
                .claim(TokenClaims.STORE_IDS, List.of(storeId.toString()))
                .build();
        SecurityContextHolder.getContext().setAuthentication(new JwtAuthenticationToken(jwt, List.of()));
    }
}
