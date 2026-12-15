package com.slsmart.dining.service;

import com.slsmart.catalog.domain.Addon;
import com.slsmart.catalog.domain.AddonGroup;
import com.slsmart.catalog.dto.StoreItem;
import com.slsmart.catalog.service.CatalogPosQuery;
import com.slsmart.dining.domain.DiningTable;
import com.slsmart.dining.domain.Tab;
import com.slsmart.dining.domain.TabItem;
import com.slsmart.dining.domain.TabItemAddon;
import com.slsmart.dining.domain.TabItemStatus;
import com.slsmart.dining.domain.TabStatus;
import com.slsmart.dining.domain.TabType;
import com.slsmart.dining.dto.CloseTabRequest;
import com.slsmart.dining.dto.MergeTabRequest;
import com.slsmart.dining.dto.OpenTabRequest;
import com.slsmart.dining.dto.PublicTableOrderRequest;
import com.slsmart.dining.dto.SendToKitchenRequest;
import com.slsmart.dining.dto.SplitTabRequest;
import com.slsmart.dining.dto.TabItemRequest;
import com.slsmart.dining.dto.TabResponse;
import com.slsmart.dining.dto.TransferTabRequest;
import com.slsmart.dining.dto.UpdateTabItemRequest;
import com.slsmart.dining.dto.UpdateTabRequest;
import com.slsmart.dining.repository.TabRepository;
import com.slsmart.inventory.domain.DocumentNumbers;
import com.slsmart.kitchen.service.KitchenTicketService;
import com.slsmart.realtime.KitchenItemUpdatedEvent;
import com.slsmart.realtime.StoreRealtimeEvent;
import com.slsmart.sales.dto.SaleResponse;
import com.slsmart.sales.dto.TabCloseLine;
import com.slsmart.sales.service.IdempotencyService;
import com.slsmart.sales.service.SaleService;
import com.slsmart.shared.audit.AuditActions;
import com.slsmart.shared.audit.AuditEvent;
import com.slsmart.shared.exception.BusinessRuleException;
import com.slsmart.shared.security.CurrentPrincipal;
import com.slsmart.shared.tenant.CrossTenantGuard;
import com.slsmart.shared.tenant.StoreContext;
import com.slsmart.shared.tenant.TenantContext;
import com.slsmart.shared.validation.Normalizers;
import com.slsmart.shared.web.PageResponse;
import com.slsmart.shared.web.Pageables;
import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.context.event.EventListener;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class TabService {

    static final String ENTITY = "TAB";
    static final String RESOURCE = "Comanda";
    private static final Map<String, String> SORTS = Map.of("createdAt", "createdAt", "number", "number");
    private static final List<TabStatus> OPEN = List.of(TabStatus.OPEN, TabStatus.AWAITING_PAYMENT);

    private final TabRepository tabs;
    private final DiningTableService tables;
    private final CatalogPosQuery catalog;
    private final KitchenTicketService kitchen;
    private final SaleService sales;
    private final IdempotencyService idempotency;
    private final CrossTenantGuard crossTenantGuard;
    private final ApplicationEventPublisher events;
    private final Clock clock;

    @SuppressWarnings("java:S107")
    public TabService(TabRepository tabs, DiningTableService tables, CatalogPosQuery catalog,
                      KitchenTicketService kitchen, SaleService sales, IdempotencyService idempotency,
                      CrossTenantGuard crossTenantGuard, ApplicationEventPublisher events, Clock clock) {
        this.tabs = tabs;
        this.tables = tables;
        this.catalog = catalog;
        this.kitchen = kitchen;
        this.sales = sales;
        this.idempotency = idempotency;
        this.crossTenantGuard = crossTenantGuard;
        this.events = events;
        this.clock = clock;
    }

    @Transactional(readOnly = true)
    public PageResponse<TabResponse> list(TabStatus status, Pageable pageable) {
        UUID storeId = StoreContext.requireStoreId();
        Pageable page = Pageables.sanitize(pageable, SORTS, Sort.by(Sort.Direction.DESC, "createdAt"));
        var result = status == null ? tabs.findByStoreId(storeId, page)
                : tabs.findByStoreIdAndStatus(storeId, status, page);
        return PageResponse.of(result, this::toResponse);
    }

    @Transactional(readOnly = true)
    public TabResponse get(UUID id) {
        return toResponse(load(id));
    }

    /** Abre comanda DELIVERY pelo checkout público ou operação interna (D-050). */
    @Transactional
    public Tab openDelivery(String guestName, String notes, UUID openedBy) {
        Tab tab = new Tab(TenantContext.requireTenantId(), StoreContext.requireStoreId(), TabType.DELIVERY,
                DocumentNumbers.next("C", clock), null, openedBy, Normalizers.text(guestName), null, null, 1,
                Normalizers.text(notes));
        Tab saved = tabs.saveAndFlush(tab);
        events.publishEvent(AuditEvent.of(AuditActions.TAB_OPENED).entity(ENTITY, saved.getId()).build());
        return saved;
    }

    @Transactional
    public Tab addDeliveryItem(Tab tab, UUID variantId, java.math.BigDecimal quantity, String notes,
                               List<UUID> addonIds) {
        CatalogPosQuery.PricedLine priced = catalog.requireSellable(variantId);
        StoreItem item = priced.item();
        TabItem line = tab.addItem(item.variantId(), item.productId(), item.displayName(), quantity,
                item.price(), Normalizers.text(notes), item.sendToKitchen());
        applyAddons(line, priced.groups(), addonIds == null ? List.of() : addonIds);
        return tabs.saveAndFlush(tab);
    }

    @Transactional
    public void sendKitchenPending(Tab tab) {
        Instant now = clock.instant();
        List<TabItem> sending = tab.getItems().stream().filter(TabItem::pendingKitchen).toList();
        if (sending.isEmpty()) {
            return;
        }
        sending.forEach(item -> item.markSent(now));
        kitchen.openTickets(tab, sending, null, now);
        tabs.saveAndFlush(tab);
        events.publishEvent(AuditEvent.of(AuditActions.TAB_SENT_KITCHEN).entity(ENTITY, tab.getId()).build());
    }

    @Transactional
    public void cancelDelivery(Tab tab, UUID actorId) {
        tab.cancel(clock.instant(), actorId);
        tab.getItems().stream().filter(item -> item.getStatus() == TabItemStatus.CANCELLED && item.wasSent())
                .forEach(item -> kitchen.cancelItem(item.getId()));
        tabs.saveAndFlush(tab);
        events.publishEvent(AuditEvent.of(AuditActions.TAB_CANCELLED).entity(ENTITY, tab.getId()).build());
    }

    @Transactional
    public SaleResponse billDelivery(Tab tab, List<com.slsmart.sales.dto.SalePaymentRequest> payments,
                                     java.math.BigDecimal discount, java.math.BigDecimal surcharge,
                                     java.util.UUID customerId, String document, String notes) {
        List<TabCloseLine> lines = tab.billableItems().stream().map(TabService::toCloseLine).toList();
        SaleResponse sale = sales.completeFromDelivery(tab.getId(), lines, payments, discount,
                surcharge, customerId, document, notes);
        tab.billableItems().forEach(item -> item.markBilled(sale.id()));
        tab.markClosed(clock.instant(), CurrentPrincipal.require().subjectId());
        tabs.saveAndFlush(tab);
        events.publishEvent(AuditEvent.of(AuditActions.TAB_CLOSED).entity(ENTITY, tab.getId()).build());
        return sale;
    }

    public Tab lockForDelivery(UUID id) {
        return tabs.lockById(id)
                .orElseThrow(() -> crossTenantGuard.notFound(ENTITY, id, RESOURCE));
    }

    @Transactional
    public TabResponse open(OpenTabRequest request) {
        if (request.type() == TabType.DELIVERY) {
            throw new BusinessRuleException("Comanda de delivery entra na fase de delivery.");
        }
        UUID storeId = StoreContext.requireStoreId();
        UUID tableId = null;
        if (request.type() == TabType.TABLE) {
            if (request.tableId() == null) {
                throw new BusinessRuleException("Informe a mesa da comanda.");
            }
            DiningTable table = tables.lock(request.tableId());
            table.occupy();
            tableId = table.getId();
        } else if (request.tableId() != null) {
            throw new BusinessRuleException("Somente comanda do tipo mesa vincula uma mesa.");
        }
        if (request.type() == TabType.NOMINAL && Normalizers.text(request.guestName()) == null) {
            throw new BusinessRuleException("Informe o nome do cliente.");
        }
        if (request.type() == TabType.ID_CARD && Normalizers.text(request.cardCode()) == null) {
            throw new BusinessRuleException("Informe o cartão de identificação.");
        }
        int covers = request.covers() == null ? 1 : request.covers();
        String qr = request.type() == TabType.QR_CODE ? UUID.randomUUID().toString().replace("-", "") : null;
        Tab tab = new Tab(TenantContext.requireTenantId(), storeId, request.type(),
                DocumentNumbers.next("C", clock), tableId, CurrentPrincipal.require().subjectId(),
                Normalizers.text(request.guestName()), Normalizers.text(request.cardCode()), qr, covers,
                Normalizers.text(request.notes()));
        Tab saved = tabs.saveAndFlush(tab);
        TabResponse response = toResponse(saved);
        events.publishEvent(AuditEvent.of(AuditActions.TAB_OPENED).entity(ENTITY, saved.getId())
                .change(null, response).build());
        publishFloor(storeId);
        return response;
    }

    /** Pedido do cliente da mesa (QR): trava a mesa, reutiliza a comanda e envia à cozinha. */
    @Transactional
    public TabResponse placeGuestOrder(DiningTable table, PublicTableOrderRequest request) {
        DiningTable locked = tables.lock(table.getId());
        locked.ensureActive();
        Tab tab = openOrReuseGuest(locked, request.guestName());
        for (TabItemRequest item : request.items()) {
            addItem(tab.getId(), item);
        }
        sendKitchenPending(lockForDelivery(tab.getId()));
        return get(tab.getId());
    }

    /** Cliente da mesa (QR): reutiliza a comanda aberta ou ocupa a mesa e abre uma nova. */
    @Transactional
    public Tab openOrReuseGuest(DiningTable table, String guestName) {
        return tabs.findByDiningTableIdAndStatusIn(table.getId(), OPEN).orElseGet(() -> {
            if (table.getStatus() != com.slsmart.dining.domain.TableStatus.OCCUPIED
                    && table.getStatus() != com.slsmart.dining.domain.TableStatus.AWAITING_PAYMENT) {
                table.occupy();
            }
            Tab tab = new Tab(table.getTenantId(), table.getStoreId(), TabType.TABLE,
                    DocumentNumbers.next("C", clock), table.getId(), null, Normalizers.text(guestName),
                    null, table.getQrToken(), 1, null);
            Tab saved = tabs.saveAndFlush(tab);
            events.publishEvent(AuditEvent.of(AuditActions.TAB_OPENED).entity(ENTITY, saved.getId()).build());
            publishFloor(table.getStoreId());
            return saved;
        });
    }

    @Transactional
    public TabResponse update(UUID id, UpdateTabRequest request) {
        Tab tab = lock(id);
        tab.updateNotes(Normalizers.text(request.notes()),
                request.covers() == null ? tab.getCovers() : request.covers(),
                Normalizers.text(request.guestName()));
        if (request.customerDocument() != null) {
            tab.setDocument(document(request.customerDocument()));
        }
        TabResponse response = toResponse(tabs.saveAndFlush(tab));
        events.publishEvent(AuditEvent.of(AuditActions.TAB_UPDATED).entity(ENTITY, id).change(null, response).build());
        return response;
    }

    @Transactional
    public TabResponse addItem(UUID id, TabItemRequest request) {
        Tab tab = lock(id);
        CatalogPosQuery.PricedLine priced = catalog.requireSellable(request.variantId());
        StoreItem item = priced.item();
        TabItem line = tab.addItem(item.variantId(), item.productId(), item.displayName(), request.quantity(),
                item.price(), Normalizers.text(request.notes()), item.sendToKitchen());
        applyAddons(line, priced.groups(), request.addonIds() == null ? List.of() : request.addonIds());
        TabResponse response = toResponse(tabs.saveAndFlush(tab));
        publishFloor(tab.getStoreId());
        return response;
    }

    @Transactional
    public TabResponse updateItem(UUID id, UUID itemId, UpdateTabItemRequest request) {
        Tab tab = lock(id);
        TabItem item = item(tab, itemId);
        item.update(request.quantity(), Normalizers.text(request.notes()));
        if (item.wasSent()) {
            kitchen.flagChange(item);
        }
        return toResponse(tabs.saveAndFlush(tab));
    }

    @Transactional
    public TabResponse cancelItem(UUID id, UUID itemId) {
        Tab tab = lock(id);
        tab.ensureCloseable();
        TabItem item = item(tab, itemId);
        item.cancel();
        if (item.wasSent()) {
            kitchen.cancelItem(item.getId());
        }
        publishFloor(tab.getStoreId());
        return toResponse(tabs.saveAndFlush(tab));
    }

    @Transactional
    public TabResponse sendToKitchen(UUID id, SendToKitchenRequest request) {
        Tab tab = lock(id);
        tab.ensureCloseable();
        Instant now = clock.instant();
        List<TabItem> sending = new ArrayList<>();
        for (UUID itemId : request.itemIds()) {
            TabItem item = item(tab, itemId);
            item.markSent(now);
            sending.add(item);
        }
        kitchen.openTickets(tab, sending, request.stationId(), now);
        Tab saved = tabs.saveAndFlush(tab);
        TabResponse response = toResponse(saved);
        events.publishEvent(AuditEvent.of(AuditActions.TAB_SENT_KITCHEN).entity(ENTITY, id)
                .change(null, response).build());
        publishFloor(tab.getStoreId());
        return response;
    }

    @Transactional
    public TabResponse requestCheck(UUID id) {
        Tab tab = lock(id);
        tab.requestCheck();
        if (tab.getDiningTableId() != null) {
            tables.lock(tab.getDiningTableId()).awaitPayment();
        }
        publishFloor(tab.getStoreId());
        return toResponse(tabs.saveAndFlush(tab));
    }

    @Transactional
    public TabResponse resume(UUID id) {
        Tab tab = lock(id);
        tab.reopenForService();
        if (tab.getDiningTableId() != null) {
            DiningTable table = tables.lock(tab.getDiningTableId());
            table.free();
            table.occupy();
        }
        publishFloor(tab.getStoreId());
        return toResponse(tabs.saveAndFlush(tab));
    }

    @Transactional
    public TabResponse transfer(UUID id, TransferTabRequest request) {
        Tab tab = lock(id);
        UUID previous = tab.getDiningTableId();
        DiningTable target = tables.lock(request.tableId());
        target.occupy();
        tab.transferTo(target.getId());
        if (previous != null && !previous.equals(target.getId())) {
            tables.lock(previous).free();
        }
        TabResponse response = toResponse(tabs.saveAndFlush(tab));
        events.publishEvent(AuditEvent.of(AuditActions.TAB_TRANSFERRED).entity(ENTITY, id)
                .change(null, response).build());
        publishFloor(tab.getStoreId());
        return response;
    }

    @Transactional
    public TabResponse merge(UUID id, MergeTabRequest request) {
        if (id.equals(request.sourceTabId())) {
            throw new BusinessRuleException("Não é possível unir a comanda a ela mesma.");
        }
        Tab target = lock(id);
        Tab source = lock(request.sourceTabId());
        if (source.getItems().isEmpty()) {
            throw new BusinessRuleException("A comanda de origem não possui itens.");
        }
        List<TabItem> moving = new ArrayList<>(source.getItems());
        for (TabItem item : moving) {
            item.moveTo(target, target.getItems().size());
            target.getItems().add(item);
        }
        source.getItems().clear();
        source.markClosed(clock.instant(), CurrentPrincipal.require().subjectId());
        if (source.getDiningTableId() != null && !source.getDiningTableId().equals(target.getDiningTableId())) {
            tables.lock(source.getDiningTableId()).free();
        }
        tabs.save(source);
        TabResponse response = toResponse(tabs.saveAndFlush(target));
        publishFloor(target.getStoreId());
        return response;
    }

    @Transactional
    public TabResponse split(UUID id, SplitTabRequest request) {
        Tab source = lock(id);
        Set<UUID> ids = new HashSet<>(request.itemIds());
        List<TabItem> moving = source.getItems().stream().filter(item -> ids.contains(item.getId())).toList();
        if (moving.size() != ids.size()) {
            throw new BusinessRuleException("Um ou mais itens não pertencem a esta comanda.");
        }
        if (moving.isEmpty() || moving.size() == source.getItems().size()) {
            throw new BusinessRuleException("A divisão deve mover parte dos itens, não todos.");
        }
        Tab created = new Tab(source.getTenantId(), source.getStoreId(), TabType.STANDALONE,
                DocumentNumbers.next("C", clock), null, CurrentPrincipal.require().subjectId(),
                source.getGuestName(), null, null, Math.max(1, source.getCovers()), source.getNotes());
        Tab saved = tabs.saveAndFlush(created);
        for (TabItem item : moving) {
            item.moveTo(saved, saved.getItems().size());
            saved.getItems().add(item);
            source.getItems().remove(item);
        }
        tabs.save(source);
        TabResponse response = toResponse(tabs.saveAndFlush(saved));
        publishFloor(source.getStoreId());
        return response;
    }

    @Transactional
    public TabResponse close(UUID id, CloseTabRequest request, String idempotencyKey) {
        return idempotency.run(idempotencyKey, Map.of("tabId", id, "body", request), TabResponse.class,
                "POST", "/api/v1/tabs/" + id + "/close", () -> persistClose(id, request));
    }

    private TabResponse persistClose(UUID id, CloseTabRequest request) {
        Tab tab = lock(id);
        tab.ensureCloseable();
        List<TabItem> selected = selectBillable(tab, request.itemIds());
        if (selected.isEmpty()) {
            throw new BusinessRuleException("Selecione ao menos um item para faturar.");
        }
        tab.applyTotals(request.discountAmount(), request.surchargeAmount());
        if (request.customerDocument() != null) {
            tab.setDocument(document(request.customerDocument()));
        }
        List<TabCloseLine> lines = selected.stream().map(TabService::toCloseLine).toList();
        SaleResponse sale = sales.completeFromTab(tab.getId(), lines, request.payments(), request.discountAmount(),
                request.surchargeAmount(), request.customerId(), request.customerDocument(), request.notes(),
                request.pin());
        selected.forEach(item -> item.markBilled(sale.id()));
        if (tab.billableItems().isEmpty()) {
            tab.markClosed(clock.instant(), CurrentPrincipal.require().subjectId());
            if (tab.getDiningTableId() != null) {
                tables.lock(tab.getDiningTableId()).free();
            }
        } else if (tab.getStatus() == TabStatus.AWAITING_PAYMENT) {
            tab.reopenForService();
        }
        Tab saved = tabs.saveAndFlush(tab);
        TabResponse response = DiningResponses.tab(saved, tableName(saved), sale);
        events.publishEvent(AuditEvent.of(AuditActions.TAB_CLOSED).entity(ENTITY, id).change(null, response).build());
        publishFloor(tab.getStoreId());
        return response;
    }

    @Transactional
    public TabResponse cancel(UUID id) {
        Tab tab = lock(id);
        tab.cancel(clock.instant(), CurrentPrincipal.require().subjectId());
        tab.getItems().stream().filter(item -> item.getStatus() == TabItemStatus.CANCELLED && item.wasSent())
                .forEach(item -> kitchen.cancelItem(item.getId()));
        if (tab.getDiningTableId() != null) {
            tables.lock(tab.getDiningTableId()).free();
        }
        TabResponse response = toResponse(tabs.saveAndFlush(tab));
        events.publishEvent(AuditEvent.of(AuditActions.TAB_CANCELLED).entity(ENTITY, id).change(null, response).build());
        publishFloor(tab.getStoreId());
        return response;
    }

    @EventListener
    @Transactional
    public void onKitchenItemUpdated(KitchenItemUpdatedEvent event) {
        tabs.lockById(event.tabId()).ifPresent(tab -> {
            tab.getItems().stream().filter(item -> item.getId().equals(event.tabItemId())).findFirst()
                    .ifPresent(item -> item.syncKitchen(event.status()));
            tabs.save(tab);
            publishFloor(tab.getStoreId());
        });
    }

    private List<TabItem> selectBillable(Tab tab, List<UUID> itemIds) {
        List<TabItem> billable = tab.billableItems();
        if (itemIds == null || itemIds.isEmpty()) {
            return billable;
        }
        Set<UUID> ids = new HashSet<>(itemIds);
        List<TabItem> selected = billable.stream().filter(item -> ids.contains(item.getId())).toList();
        if (selected.size() != ids.size()) {
            throw new BusinessRuleException("Um ou mais itens não estão disponíveis para faturar.");
        }
        return selected;
    }

    private static TabCloseLine toCloseLine(TabItem item) {
        return new TabCloseLine(item.getVariantId(), item.getProductId(), item.getDisplayName(), item.getQuantity(),
                item.getNotes(), item.getAddons().stream().map(TabItemAddon::getAddonId).toList(),
                item.getUnitPrice(),
                item.getAddons().stream()
                        .map(addon -> new TabCloseLine.LockedAddon(addon.getAddonId(), addon.getName(), addon.getPrice()))
                        .toList());
    }

    private void applyAddons(TabItem item, List<AddonGroup> groups, List<UUID> addonIds) {
        Map<UUID, AddonGroup> groupByAddon = new HashMap<>();
        Map<UUID, Integer> selected = new HashMap<>();
        for (AddonGroup group : groups) {
            selected.put(group.getId(), 0);
            for (Addon option : group.getOptions()) {
                groupByAddon.put(option.getId(), group);
            }
        }
        Set<UUID> unique = new HashSet<>();
        for (UUID addonId : addonIds) {
            if (!unique.add(addonId)) {
                throw new BusinessRuleException("Adicional duplicado no item.");
            }
            AddonGroup group = groupByAddon.get(addonId);
            if (group == null) {
                throw new BusinessRuleException("Adicional não pertence a este produto.");
            }
            Addon addon = catalog.requireAddon(group, addonId);
            item.addAddon(addon.getId(), addon.getName(), addon.getPrice());
            selected.merge(group.getId(), 1, Integer::sum);
        }
        for (AddonGroup group : groups) {
            int count = selected.getOrDefault(group.getId(), 0);
            if (count < group.getMinSelect() || count > group.getMaxSelect()) {
                throw new BusinessRuleException("Selecione de " + group.getMinSelect() + " a " + group.getMaxSelect()
                        + " opção(ões) em \"" + group.getName() + "\".");
            }
        }
    }

    private TabItem item(Tab tab, UUID itemId) {
        return tab.getItems().stream().filter(item -> item.getId().equals(itemId)).findFirst()
                .orElseThrow(() -> new BusinessRuleException("Item não encontrado nesta comanda."));
    }

    private Tab lock(UUID id) {
        return tabs.lockById(id)
                .filter(item -> item.getStoreId().equals(StoreContext.requireStoreId()))
                .orElseThrow(() -> crossTenantGuard.notFound(ENTITY, id, RESOURCE));
    }

    private Tab load(UUID id) {
        return tabs.findByIdAndStoreId(id, StoreContext.requireStoreId())
                .orElseThrow(() -> crossTenantGuard.notFound(ENTITY, id, RESOURCE));
    }

    private TabResponse toResponse(Tab tab) {
        return DiningResponses.tab(tab, tableName(tab), null);
    }

    private String tableName(Tab tab) {
        if (tab.getDiningTableId() == null) {
            return null;
        }
        return tables.load(tab.getDiningTableId()).getName();
    }

    private void publishFloor(UUID storeId) {
        events.publishEvent(StoreRealtimeEvent.floor(storeId, Map.of("type", "TABS")));
    }

    private static String document(String value) {
        String text = Normalizers.text(value);
        if (text == null) {
            return null;
        }
        String compact = text.replaceAll("[^0-9A-Za-z]", "").toUpperCase();
        if (compact.length() != 11 && compact.length() != 14) {
            throw new BusinessRuleException("Informe um CPF (11) ou CNPJ (14) válido.");
        }
        return compact;
    }
}
