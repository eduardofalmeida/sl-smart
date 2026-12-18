package com.slsmart.dining.service;

import com.slsmart.catalog.domain.Addon;
import com.slsmart.catalog.domain.AddonGroup;
import com.slsmart.catalog.dto.StoreItem;
import com.slsmart.catalog.service.CatalogPosQuery;
import com.slsmart.catalog.service.ServiceFeeEligibilityQuery;
import com.slsmart.customers.service.CustomerService;
import com.slsmart.dining.domain.DiningTable;
import com.slsmart.dining.domain.Tab;
import com.slsmart.dining.domain.TabItem;
import com.slsmart.dining.domain.TabItemAddon;
import com.slsmart.dining.domain.TabItemStatus;
import com.slsmart.dining.domain.TabStatus;
import com.slsmart.dining.domain.TabType;
import com.slsmart.dining.dto.CloseTabRequest;
import com.slsmart.dining.dto.MergeTabRequest;
import com.slsmart.dining.dto.MoveTabItemsRequest;
import com.slsmart.dining.dto.OpenTabRequest;
import com.slsmart.dining.dto.PublicTableOrderRequest;
import com.slsmart.dining.dto.SendToKitchenRequest;
import com.slsmart.dining.dto.SplitTabRequest;
import com.slsmart.dining.dto.TabCustomerRequest;
import com.slsmart.dining.dto.TabServiceFeeRequest;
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
import com.slsmart.sales.dto.ServiceCharge;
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
    private final CustomerService customers;
    private final ServiceFeeSettingsService serviceFees;
    private final ServiceFeeEligibilityQuery feeEligibility;
    private final ApplicationEventPublisher events;
    private final Clock clock;

    @SuppressWarnings("java:S107")
    public TabService(TabRepository tabs, DiningTableService tables, CatalogPosQuery catalog,
                      KitchenTicketService kitchen, SaleService sales, IdempotencyService idempotency,
                      CrossTenantGuard crossTenantGuard, CustomerService customers,
                      ServiceFeeSettingsService serviceFees, ServiceFeeEligibilityQuery feeEligibility,
                      ApplicationEventPublisher events, Clock clock) {
        this.tabs = tabs;
        this.tables = tables;
        this.catalog = catalog;
        this.kitchen = kitchen;
        this.sales = sales;
        this.idempotency = idempotency;
        this.crossTenantGuard = crossTenantGuard;
        this.customers = customers;
        this.serviceFees = serviceFees;
        this.feeEligibility = feeEligibility;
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
        if (request.type() == TabType.KIOSK) {
            throw new BusinessRuleException("Comanda de totem só é aberta pelo próprio totem.");
        }
        UUID storeId = StoreContext.requireStoreId();
        UUID tableId = null;
        if (request.type() == TabType.TABLE) {
            if (request.tableId() == null) {
                throw new BusinessRuleException("Informe a mesa da comanda.");
            }
            DiningTable table = tables.lock(request.tableId());
            // Mesa já ocupada aceita outra comanda (D-125); a trava da mesa serializa aberturas simultâneas.
            table.ensureCanOpenTab();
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
        UUID customerId = request.customerId() == null ? null
                : customers.requireActive(request.customerId()).getId();
        int covers = request.covers() == null ? 1 : request.covers();
        String qr = request.type() == TabType.QR_CODE ? UUID.randomUUID().toString().replace("-", "") : null;
        Tab tab = new Tab(TenantContext.requireTenantId(), storeId, request.type(),
                DocumentNumbers.next("C", clock), tableId, CurrentPrincipal.require().subjectId(),
                Normalizers.text(request.guestName()), Normalizers.text(request.cardCode()), qr, covers,
                Normalizers.text(request.notes()));
        if (customerId != null) {
            tab.linkCustomer(customerId);
        }
        tab.applyServiceFeePercent(serviceFees.percentForNewTab(storeId));
        Tab saved = tabs.saveAndFlush(tab);
        syncTable(tableId);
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

    /**
     * Pedido do totem (D-129): abre uma comanda {@code KIOSK} sem mesa nem garçom, lança os itens e envia à
     * cozinha por estação. O pagamento é no caixa; o totem não tem taxa de serviço.
     */
    @Transactional
    public TabResponse placeKioskOrder(String deviceName, PublicTableOrderRequest request) {
        String name = Normalizers.text(request.guestName());
        if (name == null) {
            throw new BusinessRuleException("Informe seu nome para chamarmos quando o pedido ficar pronto.");
        }
        UUID storeId = StoreContext.requireStoreId();
        Tab tab = new Tab(TenantContext.requireTenantId(), storeId, TabType.KIOSK, DocumentNumbers.next("C", clock),
                null, null, name, null, null, 1, "Totem: " + deviceName);
        Tab saved = tabs.saveAndFlush(tab);
        events.publishEvent(AuditEvent.of(AuditActions.TAB_OPENED).entity(ENTITY, saved.getId()).build());
        for (TabItemRequest item : request.items()) {
            addItem(saved.getId(), item);
        }
        sendKitchenPending(lockForDelivery(saved.getId()));
        publishFloor(storeId);
        return get(saved.getId());
    }

    /**
     * Cliente da mesa (QR): o nome identifica a comanda dele na mesa (D-125). Retoma a comanda aberta
     * com o mesmo nome (sem diferenciar maiúsculas) ou abre uma nova na mesma mesa. A mesa já chega travada.
     */
    @Transactional
    public Tab openOrReuseGuest(DiningTable table, String guestName) {
        String name = Normalizers.text(guestName);
        if (name == null) {
            throw new BusinessRuleException("Informe seu nome para fazer o pedido.");
        }
        return tabs.findByDiningTableIdAndStatusInOrderByCreatedAtAsc(table.getId(), OPEN).stream()
                .filter(tab -> name.equalsIgnoreCase(Normalizers.text(tab.getGuestName())))
                .findFirst()
                .orElseGet(() -> {
                    table.ensureCanOpenTab();
                    Tab tab = new Tab(table.getTenantId(), table.getStoreId(), TabType.TABLE,
                            // O QR é da mesa; várias comandas de clientes não podem repetir o token único da comanda.
                            DocumentNumbers.next("C", clock), table.getId(), null, name,
                            null, null, 1, null);
                    tab.applyServiceFeePercent(serviceFees.percentForNewTab(table.getStoreId()));
                    Tab saved = tabs.saveAndFlush(tab);
                    syncTable(table.getId());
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

    /** Vincula ou desvincula o cliente cadastrado (D-121). Cliente inativo não pode ser vinculado. */
    @Transactional
    public TabResponse linkCustomer(UUID id, TabCustomerRequest request) {
        Tab tab = lock(id);
        UUID before = tab.getCustomerId();
        UUID after = request.customerId() == null ? null : customers.requireActive(request.customerId()).getId();
        tab.linkCustomer(after);
        TabResponse response = toResponse(tabs.saveAndFlush(tab));
        Map<String, Object> was = new HashMap<>();
        was.put("customerId", before);
        Map<String, Object> now = new HashMap<>();
        now.put("customerId", after);
        events.publishEvent(AuditEvent.of(AuditActions.TAB_CUSTOMER_CHANGED).entity(ENTITY, id)
                .change(was, now).build());
        return response;
    }

    /** Remove ou reativa a taxa de serviço com motivo obrigatório (D-124); qualquer operador da comanda pode. */
    @Transactional
    public TabResponse setServiceFee(UUID id, TabServiceFeeRequest request) {
        Tab tab = lock(id);
        String reason = Normalizers.text(request.reason());
        if (reason == null) {
            throw new BusinessRuleException("Informe o motivo para alterar a taxa de serviço.");
        }
        boolean before = tab.isServiceFeeWaived();
        tab.waiveServiceFee(Boolean.TRUE.equals(request.waived()), reason);
        TabResponse response = toResponse(tabs.saveAndFlush(tab));
        events.publishEvent(AuditEvent.of(AuditActions.TAB_SERVICE_FEE_CHANGED).entity(ENTITY, id)
                .change(Map.of("serviceFeeWaived", before), Map.of("serviceFeeWaived", tab.isServiceFeeWaived()))
                .reason(reason).build());
        publishFloor(tab.getStoreId());
        return response;
    }

    @Transactional
    public TabResponse addItem(UUID id, TabItemRequest request) {
        Tab tab = lock(id);
        CatalogPosQuery.PricedLine priced = catalog.requireSellable(request.variantId());
        StoreItem item = priced.item();
        TabItem line = tab.addItem(item.variantId(), item.productId(), item.displayName(), request.quantity(),
                item.price(), Normalizers.text(request.notes()), item.sendToKitchen());
        if (tab.getServiceFeePercent() != null) {
            line.markServiceFeeExempt(feeEligibility.exempt(item.productId()));
        }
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
        Tab saved = tabs.saveAndFlush(tab);
        syncTable(saved.getDiningTableId());
        publishFloor(tab.getStoreId());
        return toResponse(saved);
    }

    @Transactional
    public TabResponse resume(UUID id) {
        Tab tab = lock(id);
        tab.reopenForService();
        Tab saved = tabs.saveAndFlush(tab);
        syncTable(saved.getDiningTableId());
        publishFloor(tab.getStoreId());
        return toResponse(saved);
    }

    @Transactional
    public TabResponse transfer(UUID id, TransferTabRequest request) {
        Tab tab = lock(id);
        UUID previous = tab.getDiningTableId();
        DiningTable target = tables.lock(request.tableId());
        target.ensureCanOpenTab();
        tab.transferTo(target.getId());
        Tab saved = tabs.saveAndFlush(tab);
        if (previous != null && !previous.equals(target.getId())) {
            syncTable(previous);
        }
        syncTable(target.getId());
        TabResponse response = toResponse(saved);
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
        if (target.getCustomerId() == null && source.getCustomerId() != null) {
            target.linkCustomer(source.getCustomerId());
        }
        source.markClosed(clock.instant(), CurrentPrincipal.require().subjectId());
        tabs.save(source);
        Tab saved = tabs.saveAndFlush(target);
        syncTable(source.getDiningTableId());
        if (saved.getDiningTableId() != null && !saved.getDiningTableId().equals(source.getDiningTableId())) {
            syncTable(saved.getDiningTableId());
        }
        TabResponse response = toResponse(saved);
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
        // A comanda separada fica na mesma mesa da origem (D-125); sem mesa, é avulsa.
        boolean onTable = source.getDiningTableId() != null;
        Tab created = new Tab(source.getTenantId(), source.getStoreId(), onTable ? TabType.TABLE : TabType.STANDALONE,
                DocumentNumbers.next("C", clock), source.getDiningTableId(), CurrentPrincipal.require().subjectId(),
                source.getGuestName(), null, null, Math.max(1, source.getCovers()), source.getNotes());
        created.copyServiceFee(source);
        Tab saved = tabs.saveAndFlush(created);
        for (TabItem item : moving) {
            item.moveTo(saved, saved.getItems().size());
            saved.getItems().add(item);
            source.getItems().remove(item);
        }
        tabs.save(source);
        TabResponse response = toResponse(tabs.saveAndFlush(saved));
        syncTable(source.getDiningTableId());
        publishFloor(source.getStoreId());
        return response;
    }

    /**
     * Move itens ainda não faturados para outra comanda aberta da loja, na mesma mesa ou em outra (D-125).
     * A isenção da taxa de serviço é recalculada para a comanda de destino.
     */
    @Transactional
    public TabResponse moveItems(UUID id, MoveTabItemsRequest request) {
        if (id.equals(request.targetTabId())) {
            throw new BusinessRuleException("Escolha outra comanda para receber os itens.");
        }
        // Trava sempre na mesma ordem para duas movimentações cruzadas não se bloquearem.
        boolean sourceFirst = id.compareTo(request.targetTabId()) < 0;
        Tab first = lock(sourceFirst ? id : request.targetTabId());
        Tab second = lock(sourceFirst ? request.targetTabId() : id);
        Tab source = sourceFirst ? first : second;
        Tab target = sourceFirst ? second : first;
        source.ensureCloseable();
        target.ensureOpen();
        Set<UUID> ids = new HashSet<>(request.itemIds());
        List<TabItem> moving = source.getItems().stream().filter(item -> ids.contains(item.getId())).toList();
        if (moving.size() != ids.size()) {
            throw new BusinessRuleException("Um ou mais itens não pertencem a esta comanda.");
        }
        if (moving.stream().anyMatch(item -> item.isBilled() || item.getStatus() == TabItemStatus.CANCELLED)) {
            throw new BusinessRuleException("Itens faturados ou cancelados não podem ser movidos.");
        }
        for (TabItem item : moving) {
            item.moveTo(target, target.getItems().size());
            target.getItems().add(item);
            source.getItems().remove(item);
            item.markServiceFeeExempt(target.getServiceFeePercent() != null && feeEligibility.exempt(item.getProductId()));
        }
        tabs.save(source);
        Tab saved = tabs.saveAndFlush(target);
        Map<String, Object> was = new HashMap<>();
        was.put("tabId", source.getId());
        was.put("itemIds", request.itemIds());
        events.publishEvent(AuditEvent.of(AuditActions.TAB_ITEMS_MOVED).entity(ENTITY, source.getId())
                .change(was, Map.of("tabId", saved.getId())).build());
        publishFloor(source.getStoreId());
        return toResponse(source);
    }

    @Transactional
    public TabResponse close(UUID id, CloseTabRequest request, String idempotencyKey) {
        return idempotency.run(idempotencyKey, Map.of("tabId", id, "body", request), TabResponse.class,
                "POST", "/api/v1/tabs/" + id + "/close", () -> persistClose(id, request));
    }

    /** Fechamento de uma comanda; também usado pelo fechamento da mesa inteira (D-125), na mesma transação. */
    TabResponse persistClose(UUID id, CloseTabRequest request) {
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
        // Cliente informado no fechamento vale para esta venda; sem ele, vale o cliente da comanda (D-121).
        UUID customerId = request.customerId() != null ? request.customerId() : tab.getCustomerId();
        // Taxa de serviço só dos itens escolhidos neste fechamento; o garçom é quem abriu a comanda (D-124).
        ServiceCharge charge = new ServiceCharge(tab.serviceFeeFor(selected), tab.getOpenedBy());
        SaleResponse sale = sales.completeFromTab(tab.getId(), lines, request.payments(), request.discountAmount(),
                request.surchargeAmount(), customerId, request.customerDocument(), request.notes(),
                request.pin(), charge);
        selected.forEach(item -> item.markBilled(sale.id()));
        if (tab.billableItems().isEmpty()) {
            tab.markClosed(clock.instant(), CurrentPrincipal.require().subjectId());
        } else if (tab.getStatus() == TabStatus.AWAITING_PAYMENT) {
            tab.reopenForService();
        }
        Tab saved = tabs.saveAndFlush(tab);
        syncTable(saved.getDiningTableId());
        TabResponse response = DiningResponses.tab(saved, tableName(saved), customerName(saved), sale);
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
        Tab saved = tabs.saveAndFlush(tab);
        syncTable(saved.getDiningTableId());
        TabResponse response = toResponse(saved);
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

    private void syncTable(UUID tableId) {
        if (tableId != null) {
            tables.sync(tableId);
        }
    }

    TabResponse toResponse(Tab tab) {
        return DiningResponses.tab(tab, tableName(tab), customerName(tab), null);
    }

    private String customerName(Tab tab) {
        if (tab.getCustomerId() == null) {
            return null;
        }
        return customers.names(List.of(tab.getCustomerId())).get(tab.getCustomerId());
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
