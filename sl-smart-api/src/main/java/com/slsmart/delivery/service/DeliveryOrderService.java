package com.slsmart.delivery.service;

import com.slsmart.catalog.dto.AddonGroupResponse;
import com.slsmart.catalog.dto.StoreItem;
import com.slsmart.catalog.service.CatalogPosQuery;
import com.slsmart.catalog.service.CategoryService;
import com.slsmart.catalog.service.StorePricingService;
import com.slsmart.customers.service.CustomerLedgerService;
import com.slsmart.customers.service.CustomerService;
import com.slsmart.customers.service.LoyaltyProgram;
import com.slsmart.delivery.domain.Coupon;
import com.slsmart.delivery.domain.DeliveryOrder;
import com.slsmart.delivery.domain.DeliveryOrderItem;
import com.slsmart.delivery.domain.DeliveryOrderItemAddon;
import com.slsmart.delivery.domain.DeliveryStatus;
import com.slsmart.delivery.domain.DeliveryStatusHistory;
import com.slsmart.delivery.domain.DeliveryStockState;
import com.slsmart.delivery.domain.DeliveryZone;
import com.slsmart.delivery.domain.FulfillmentType;
import com.slsmart.delivery.domain.StockDeductOn;
import com.slsmart.delivery.domain.StoreSettings;
import com.slsmart.delivery.dto.DeliveryActionRequest;
import com.slsmart.delivery.dto.DeliveryResponses;
import com.slsmart.delivery.dto.DeliveryStepBackRequest;
import com.slsmart.delivery.dto.PublicCheckoutLine;
import com.slsmart.delivery.dto.PublicCheckoutRequest;
import com.slsmart.delivery.repository.DeliveryOrderRepository;
import com.slsmart.delivery.repository.DeliveryStatusHistoryRepository;
import com.slsmart.dining.domain.Tab;
import com.slsmart.dining.domain.TabItem;
import com.slsmart.dining.service.TabService;
import com.slsmart.identity.repository.AppUserRepository;
import com.slsmart.inventory.domain.DocumentNumbers;
import com.slsmart.inventory.domain.StockReason;
import com.slsmart.inventory.service.LedgerCommand;
import com.slsmart.inventory.service.StockLedger;
import com.slsmart.media.domain.ImageFormat;
import com.slsmart.media.domain.ImageSize;
import com.slsmart.media.service.MediaService;
import com.slsmart.realtime.StoreRealtimeEvent;
import com.slsmart.sales.domain.PaymentKind;
import com.slsmart.sales.dto.PaymentMethodResponse;
import com.slsmart.sales.dto.SalePaymentRequest;
import com.slsmart.sales.dto.SaleResponse;
import com.slsmart.sales.service.IdempotencyService;
import com.slsmart.sales.service.PaymentMethodService;
import com.slsmart.shared.audit.AuditActions;
import com.slsmart.shared.audit.AuditEvent;
import com.slsmart.shared.domain.Address;
import com.slsmart.shared.exception.BusinessRuleException;
import com.slsmart.shared.security.CurrentPrincipal;
import com.slsmart.shared.tenant.CrossTenantGuard;
import com.slsmart.shared.tenant.StoreContext;
import com.slsmart.shared.tenant.TenantContext;
import com.slsmart.shared.validation.Normalizers;
import com.slsmart.shared.web.PageResponse;
import com.slsmart.shared.web.Pageables;
import com.slsmart.tenant.domain.Store;
import com.slsmart.whatsapp.domain.WhatsAppTemplates;
import com.slsmart.whatsapp.service.DeliveryNotifyEvent;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class DeliveryOrderService {

    static final String ENTITY = "DELIVERY_ORDER";
    static final String RESOURCE = "Pedido de delivery";
    static final String REF = "DELIVERY";
    private static final List<DeliveryStatus> OPEN = List.of(DeliveryStatus.NEW, DeliveryStatus.ACCEPTED,
            DeliveryStatus.PREPARING, DeliveryStatus.READY, DeliveryStatus.DISPATCHED);
    private static final List<DeliveryStatus> CLOSED = List.of(DeliveryStatus.DELIVERED, DeliveryStatus.REJECTED,
            DeliveryStatus.CANCELLED);
    private static final int OPEN_LIMIT = 100;
    private static final int CLOSED_LIMIT = 20;

    private final DeliveryOrderRepository orders;
    private final DeliveryStatusHistoryRepository history;
    private final DeliverySettingsService settings;
    private final StorePricingService pricing;
    private final CatalogPosQuery catalog;
    private final CategoryService categories;
    private final TabService tabs;
    private final StockLedger ledger;
    private final PaymentMethodService paymentMethods;
    private final IdempotencyService idempotency;
    private final AppUserRepository users;
    private final MediaService media;
    private final CustomerService customers;
    private final CustomerLedgerService loyalty;
    private final CrossTenantGuard crossTenantGuard;
    private final ApplicationEventPublisher events;
    private final Clock clock;

    @SuppressWarnings("java:S107")
    public DeliveryOrderService(DeliveryOrderRepository orders, DeliveryStatusHistoryRepository history,
                                DeliverySettingsService settings, StorePricingService pricing,
                                CatalogPosQuery catalog, CategoryService categories, TabService tabs,
                                StockLedger ledger, PaymentMethodService paymentMethods,
                                IdempotencyService idempotency, AppUserRepository users, MediaService media,
                                CustomerService customers, CustomerLedgerService loyalty,
                                CrossTenantGuard crossTenantGuard, ApplicationEventPublisher events, Clock clock) {
        this.orders = orders;
        this.history = history;
        this.settings = settings;
        this.pricing = pricing;
        this.catalog = catalog;
        this.categories = categories;
        this.tabs = tabs;
        this.ledger = ledger;
        this.paymentMethods = paymentMethods;
        this.idempotency = idempotency;
        this.users = users;
        this.media = media;
        this.customers = customers;
        this.loyalty = loyalty;
        this.crossTenantGuard = crossTenantGuard;
        this.events = events;
        this.clock = clock;
    }

    @Transactional
    public DeliveryResponses.PublicStore storefront(Store store) {
        StoreSettings cfg = settings.requireSettings();
        String logo = null;
        if (store.getLogoMediaId() != null && store.getLogoFormat() != null) {
            logo = ImageFormat.fromExtension(store.getLogoFormat())
                    .map(format -> media.url(store.getLogoMediaId(), format, ImageSize.LARGE))
                    .orElse(null);
        }
        List<PaymentMethodResponse> methods = paymentMethods.list().stream()
                .filter(PaymentMethodResponse::active)
                .filter(method -> PublicCheckoutPayments.ALLOWED.contains(method.kind()))
                .toList();
        return new DeliveryResponses.PublicStore(store.getSlug(), store.getName(), store.getType().name(),
                store.getPhone(), store.getWhatsapp(), store.getTimezone(), store.getPrimaryColor(), logo,
                settings.isOpenNow(), cfg.isDeliveryEnabled(), cfg.isPickupEnabled(), cfg.getMinOrderAmount(),
                cfg.getPrepMinutes(), cfg.getServiceFee(), cfg.isRequireAdult(), settings.listHours(),
                DeliveryResponses.address(store.getAddress()), methods, cfg.getStorefrontTheme());
    }

    @Transactional
    public PageResponse<StoreItem> menu(String search, UUID categoryId) {
        settings.requireSettings();
        return pricing.items(search, categoryId, null, PageRequest.of(0, Pageables.MAX_PAGE_SIZE));
    }

    @Transactional
    public DeliveryResponses.PublicItem item(UUID variantId) {
        CatalogPosQuery.PricedLine priced = catalog.requireSellable(variantId);
        List<AddonGroupResponse> groups = catalog.addonGroupsOf(priced.variant().getProduct());
        return new DeliveryResponses.PublicItem(priced.item(), groups);
    }

    @Transactional
    public List<com.slsmart.catalog.dto.CategoryResponse> publicCategories() {
        return categories.list().stream().filter(com.slsmart.catalog.dto.CategoryResponse::active).toList();
    }

    @Transactional
    public DeliveryResponses.Quote quote(Store store, FulfillmentType fulfillment, String zip, String couponCode,
                                         List<PublicCheckoutLine> lines) {
        PricedCart cart = priceCart(store, fulfillment, zip, couponCode, lines, false);
        return new DeliveryResponses.Quote(fulfillment, settings.isOpenNow(), cart.subtotal, cart.discount,
                cart.deliveryFee, cart.serviceFee, cart.total, cart.minOrder, cart.etaMinutes,
                cart.zone == null ? null : cart.zone.getId(), cart.zone == null ? null : cart.zone.getName());
    }

    @Transactional
    public DeliveryResponses.Order checkout(Store store, PublicCheckoutRequest request, String idempotencyKey) {
        return idempotency.run(idempotencyKey, request, DeliveryResponses.Order.class, "POST",
                "/api/v1/public/stores/" + store.getSlug() + "/checkout", () -> persistCheckout(store, request));
    }

    @Transactional(readOnly = true)
    public DeliveryResponses.PublicTracking track(String code, String phone) {
        DeliveryOrder order = orders.findByStoreIdAndTrackingCode(StoreContext.requireStoreId(), code.trim())
                .orElseThrow(() -> new BusinessRuleException("Pedido não encontrado."));
        if (!samePhone(order.getCustomerPhone(), phone)) {
            throw new BusinessRuleException("Pedido não encontrado.");
        }
        return DeliveryResponses.publicTracking(order, history.findByOrderIdOrderByCreatedAtAsc(order.getId()));
    }

    /**
     * Pedidos dos últimos 30 dias do telefone informado (máx. 20).
     * Aceita com ou sem +55; telefone curto demais → lista vazia.
     */
    @Transactional(readOnly = true)
    public List<DeliveryResponses.OrderSummary> trackByPhone(String phone) {
        String normalized = Normalizers.phone(phone);
        if (normalized == null) {
            return List.of();
        }
        String digits = normalized.startsWith("+") ? normalized.substring(1) : normalized;
        if (digits.length() < 10) {
            return List.of();
        }
        String local = digits.startsWith("55") && digits.length() >= 12 ? digits.substring(2) : digits;
        String withCountry = local.startsWith("55") ? local : "55" + local;
        Instant since = clock.instant().minus(java.time.Duration.ofDays(30));
        return orders.findRecentByPhone(StoreContext.requireStoreId(), normalized, local, withCountry, since,
                        PageRequest.of(0, 20))
                .stream()
                .map(DeliveryResponses::summary)
                .toList();
    }

    @Transactional(readOnly = true)
    public List<DeliveryResponses.Order> list(DeliveryStatus status) {
        UUID storeId = StoreContext.requireStoreId();
        List<DeliveryOrder> rows = new ArrayList<>();
        if (status != null) {
            rows.addAll(orders.findByStoreIdAndStatusOrderByCreatedAtDesc(storeId, status,
                    org.springframework.data.domain.PageRequest.of(0, OPEN_LIMIT)));
        } else {
            rows.addAll(orders.findByStoreIdAndStatusInOrderByCreatedAtDesc(storeId, OPEN,
                    org.springframework.data.domain.PageRequest.of(0, OPEN_LIMIT)));
            for (DeliveryStatus closed : CLOSED) {
                rows.addAll(orders.findByStoreIdAndStatusOrderByCreatedAtDesc(storeId, closed,
                        org.springframework.data.domain.PageRequest.of(0, CLOSED_LIMIT)));
            }
        }
        return rows.stream().map(order -> DeliveryResponses.order(order, List.of())).toList();
    }

    @Transactional(readOnly = true)
    public DeliveryResponses.Order get(UUID id) {
        DeliveryOrder order = load(id);
        return DeliveryResponses.order(order, history.findByOrderIdOrderByCreatedAtAsc(order.getId()));
    }

    @Transactional
    public DeliveryResponses.Order accept(UUID id) {
        DeliveryOrder order = lock(id);
        if (order.getStatus() != DeliveryStatus.NEW) {
            throw new BusinessRuleException("Somente pedido novo pode ser aceito.");
        }
        Instant now = clock.instant();
        Tab tab = tabs.lockForDelivery(order.getTabId());
        tabs.sendKitchenPending(tab);
        if (settings.requireSettings().getStockDeductOn() == StockDeductOn.ACCEPT) {
            consumeStock(order);
        }
        change(order, DeliveryStatus.ACCEPTED, now, null);
        notifyCustomer(order, WhatsAppTemplates.CUSTOMER_ACCEPTED);
        return saved(order, AuditActions.DELIVERY_ORDER_ACCEPTED);
    }

    @Transactional
    public DeliveryResponses.Order reject(UUID id, DeliveryActionRequest request) {
        DeliveryOrder order = lock(id);
        if (order.getStatus() != DeliveryStatus.NEW) {
            throw new BusinessRuleException("Somente pedido novo pode ser recusado.");
        }
        Instant now = clock.instant();
        releaseStock(order);
        tabs.cancelDelivery(tabs.lockForDelivery(order.getTabId()), actor());
        change(order, DeliveryStatus.REJECTED, now, Normalizers.text(request == null ? null : request.reason()));
        notifyCustomer(order, WhatsAppTemplates.CUSTOMER_REJECTED);
        return saved(order, AuditActions.DELIVERY_ORDER_REJECTED);
    }

    @Transactional
    public DeliveryResponses.Order advance(UUID id, DeliveryStatus next) {
        DeliveryOrder order = lock(id);
        DeliveryStatus current = order.getStatus();
        if (next == DeliveryStatus.PREPARING && current != DeliveryStatus.ACCEPTED) {
            throw new BusinessRuleException("O pedido precisa estar aceito para ir à produção.");
        }
        if (next == DeliveryStatus.READY && current != DeliveryStatus.ACCEPTED && current != DeliveryStatus.PREPARING) {
            throw new BusinessRuleException("O pedido ainda não pode ser marcado como pronto.");
        }
        change(order, next, clock.instant(), null);
        if (next == DeliveryStatus.PREPARING) {
            notifyCustomer(order, WhatsAppTemplates.CUSTOMER_PREPARING);
        } else if (next == DeliveryStatus.READY) {
            notifyCustomer(order, WhatsAppTemplates.CUSTOMER_READY);
        }
        return saved(order, AuditActions.DELIVERY_ORDER_ACCEPTED);
    }

    @Transactional
    public DeliveryResponses.Order dispatch(UUID id, DeliveryActionRequest request) {
        DeliveryOrder order = lock(id);
        if (order.getFulfillment() != FulfillmentType.DELIVERY) {
            throw new BusinessRuleException("Retirada no local não é despachada.");
        }
        if (order.getStatus() != DeliveryStatus.READY && order.getStatus() != DeliveryStatus.ACCEPTED
                && order.getStatus() != DeliveryStatus.PREPARING) {
            throw new BusinessRuleException("O pedido precisa estar pronto para despachar.");
        }
        if (request == null || request.courierId() == null) {
            throw new BusinessRuleException("Informe o entregador.");
        }
        settings.requireActiveCourier(request.courierId());
        order.assignCourier(request.courierId());
        change(order, DeliveryStatus.DISPATCHED, clock.instant(), null);
        notifyCustomer(order, WhatsAppTemplates.CUSTOMER_DISPATCHED);
        return saved(order, AuditActions.DELIVERY_ORDER_DISPATCHED);
    }

    @Transactional
    public DeliveryResponses.Order deliver(UUID id, DeliveryActionRequest request) {
        DeliveryOrder order = lock(id);
        if (order.getFulfillment() == FulfillmentType.DELIVERY && order.getStatus() != DeliveryStatus.DISPATCHED) {
            throw new BusinessRuleException("Despache o pedido antes de entregar.");
        }
        if (order.getFulfillment() == FulfillmentType.PICKUP
                && order.getStatus() != DeliveryStatus.READY && order.getStatus() != DeliveryStatus.ACCEPTED
                && order.getStatus() != DeliveryStatus.PREPARING) {
            throw new BusinessRuleException("O pedido ainda não está pronto para retirada.");
        }
        if (settings.requireSettings().getStockDeductOn() == StockDeductOn.DELIVER) {
            consumeStock(order);
        }
        Tab tab = tabs.lockForDelivery(order.getTabId());
        BigDecimal surcharge = order.getDeliveryFee().add(order.getServiceFee());
        UUID customerId = captureCustomer(order);
        SaleResponse sale = tabs.billDelivery(tab, salePaymentsFor(order, request), order.getDiscountAmount(),
                surcharge, customerId, order.getCustomerDocument(), order.getNotes());
        if (order.getLoyaltyPointsRedeemed() > 0 && customerId != null) {
            loyalty.redeemFromSale(customerId, sale.id(), order.getLoyaltyPointsRedeemed(),
                    "Resgate no delivery " + order.getNumber());
        }
        order.linkSale(sale.id());
        change(order, DeliveryStatus.DELIVERED, clock.instant(), null);
        notifyCustomer(order, WhatsAppTemplates.CUSTOMER_DELIVERED);
        return saved(order, AuditActions.DELIVERY_ORDER_DELIVERED);
    }

    /**
     * Volta uma etapa (D-123): {@code PREPARING → ACCEPTED}, {@code READY → PREPARING} ou {@code DISPATCHED → READY}.
     * Não mexe em tickets, estoque, venda nem fidelidade e não avisa o cliente.
     */
    @Transactional
    public DeliveryResponses.Order stepBack(UUID id, DeliveryStepBackRequest request) {
        DeliveryOrder order = lock(id);
        DeliveryStatus current = order.getStatus();
        DeliveryStatus previous = current.previousStep();
        if (previous == null) {
            throw new BusinessRuleException(current == DeliveryStatus.ACCEPTED
                    ? "Pedido aceito não volta para novo: a cozinha e o estoque já foram acionados. Cancele, se preciso."
                    : current == DeliveryStatus.NEW
                    ? "Pedido novo não tem etapa anterior."
                    : "Pedido encerrado não volta de etapa.");
        }
        String reason = Normalizers.text(request == null ? null : request.reason());
        if (reason == null) {
            throw new BusinessRuleException("Informe o motivo para voltar a etapa.");
        }
        Instant now = clock.instant();
        order.stepBack(previous);
        history.save(new DeliveryStatusHistory(order.getTenantId(), order.getId(), current, previous, reason, now,
                actor()));
        DeliveryOrder saved = orders.saveAndFlush(order);
        events.publishEvent(AuditEvent.of(AuditActions.DELIVERY_ORDER_STEPPED_BACK).entity(ENTITY, saved.getId())
                .change(Map.of("status", current.name()), Map.of("status", previous.name())).reason(reason).build());
        publish(saved.getStoreId());
        return DeliveryResponses.order(saved, history.findByOrderIdOrderByCreatedAtAsc(saved.getId()));
    }

    @Transactional
    public DeliveryResponses.Order cancel(UUID id, DeliveryActionRequest request) {
        DeliveryOrder order = lock(id);
        if (!order.getStatus().cancellable()) {
            throw new BusinessRuleException("Este pedido não pode mais ser cancelado.");
        }
        if (order.getStockState() == DeliveryStockState.RESERVED) {
            releaseStock(order);
        }
        tabs.cancelDelivery(tabs.lockForDelivery(order.getTabId()), actor());
        change(order, DeliveryStatus.CANCELLED, clock.instant(),
                Normalizers.text(request == null ? null : request.reason()));
        notifyCustomer(order, WhatsAppTemplates.CUSTOMER_CANCELLED);
        return saved(order, AuditActions.DELIVERY_ORDER_CANCELLED);
    }

    private DeliveryResponses.Order persistCheckout(Store store, PublicCheckoutRequest request) {
        if (!settings.isOpenNow()) {
            throw new BusinessRuleException("A loja está fechada no momento.");
        }
        PricedCart cart = priceCart(store, request.fulfillment(), request.zipCode(), request.couponCode(),
                request.items(), true);
        StoreSettings cfg = settings.requireSettings();
        if (cfg.isRequireAdult() && cart.ageRestricted && !request.adultConfirmed()) {
            throw new BusinessRuleException("Confirme a maioridade para concluir o pedido.");
        }
        UUID opener = users.findActiveOwnerIds(store.getTenantId()).stream().findFirst()
                .orElseThrow(() -> new BusinessRuleException("A loja não possui proprietário ativo."));
        Tab tab = tabs.openDelivery(request.customerName(), request.notes(), opener);
        for (PublicCheckoutLine line : request.items()) {
            tab = tabs.addDeliveryItem(tab, line.variantId(), line.quantity(), line.notes(), line.addonIds());
        }
        int redeemPoints = request.redeemPoints() == null ? 0 : request.redeemPoints();
        BigDecimal loyaltyDiscount = BigDecimal.ZERO.setScale(2);
        if (redeemPoints > 0 && !loyalty.program().enabled()) {
            throw new BusinessRuleException("O programa de pontos está desligado.");
        }
        if (redeemPoints > 0) {
            int available = loyalty.pointsByPhone(Normalizers.phone(request.customerPhone()));
            int maxBySubtotal = loyalty.pointsFor(cart.subtotal.subtract(cart.discount).max(BigDecimal.ZERO));
            if (redeemPoints > available) {
                throw new BusinessRuleException("Pontos insuficientes para o resgate.");
            }
            if (redeemPoints > maxBySubtotal) {
                throw new BusinessRuleException("O resgate não pode superar o subtotal do pedido.");
            }
            loyaltyDiscount = loyalty.discountFor(redeemPoints);
        }
        BigDecimal discount = cart.discount.add(loyaltyDiscount);
        BigDecimal orderTotal = cart.subtotal.subtract(discount).add(cart.deliveryFee).add(cart.serviceFee);
        if (orderTotal.signum() < 0) {
            orderTotal = BigDecimal.ZERO.setScale(2);
        }
        List<PublicCheckoutPayments.Line> paymentLines = PublicCheckoutPayments.normalize(request, orderTotal);
        BigDecimal changeFor = PublicCheckoutPayments.normalizeChangeFor(request.changeFor(), paymentLines);
        DeliveryOrder order = new DeliveryOrder(store.getTenantId(), store.getId(), tab.getId(),
                DocumentNumbers.next("D", clock), trackingCode(), request.fulfillment(),
                Normalizers.text(request.customerName()), Normalizers.phone(request.customerPhone()),
                document(request.customerDocument()), paymentLines.getFirst().kind(), request.adultConfirmed(),
                Normalizers.text(request.notes()));
        if (request.fulfillment() == FulfillmentType.DELIVERY) {
            order.address(Normalizers.postalCode(request.zipCode()), Normalizers.text(request.street()),
                    Normalizers.text(request.addressNumber()), Normalizers.text(request.complement()),
                    Normalizers.text(request.district()), Normalizers.text(request.city()),
                    Normalizers.text(request.state()), cart.zone.getId());
        }
        if (cart.coupon != null) {
            order.setCoupon(cart.coupon.getId());
        }
        if (redeemPoints > 0) {
            order.applyLoyaltyRedeem(redeemPoints);
        }
        order.applyTotals(cart.subtotal, discount, cart.deliveryFee, cart.serviceFee);
        order.applyPaymentIntent(
                paymentLines.getFirst().kind(),
                paymentLines.getFirst().amount(),
                paymentLines.size() > 1 ? paymentLines.get(1).kind() : null,
                paymentLines.size() > 1 ? paymentLines.get(1).amount() : null,
                changeFor);
        snapshotItems(order, tab);
        reserveStock(order);
        DeliveryOrder saved = orders.saveAndFlush(order);
        history.save(new DeliveryStatusHistory(saved.getTenantId(), saved.getId(), null, DeliveryStatus.NEW, null,
                clock.instant(), opener));
        captureCustomer(saved);
        notifyStore(store, saved);
        notifyCustomer(saved, WhatsAppTemplates.CUSTOMER_NEW);
        events.publishEvent(AuditEvent.of(AuditActions.DELIVERY_ORDER_CREATED).entity(ENTITY, saved.getId()).build());
        publish(saved.getStoreId());
        return DeliveryResponses.publicOrder(saved);
    }

    private List<SalePaymentRequest> salePaymentsFor(DeliveryOrder order, DeliveryActionRequest request) {
        if (request != null && request.paymentMethodId() != null && !order.hasSplitPayment()) {
            BigDecimal amount = order.getTotal();
            BigDecimal received = order.getPaymentKind() == PaymentKind.CASH && order.getChangeFor() != null
                    ? order.getChangeFor()
                    : amount;
            return List.of(new SalePaymentRequest(request.paymentMethodId(), amount, received));
        }
        List<SalePaymentRequest> lines = new ArrayList<>();
        lines.add(toSalePayment(order.getPaymentKind(), order.primaryPaymentAmount(),
                order.getPaymentKind() == PaymentKind.CASH ? order.getChangeFor() : null));
        if (order.getPaymentKind2() != null && order.getPaymentAmount2() != null) {
            lines.add(toSalePayment(order.getPaymentKind2(), order.getPaymentAmount2(),
                    order.getPaymentKind2() == PaymentKind.CASH ? order.getChangeFor() : null));
        }
        return lines;
    }

    private SalePaymentRequest toSalePayment(PaymentKind kind, BigDecimal amount, BigDecimal changeFor) {
        UUID methodId = paymentMethods.requireActiveOfKind(kind).getId();
        BigDecimal received = kind == PaymentKind.CASH ? (changeFor != null ? changeFor : amount) : amount;
        return new SalePaymentRequest(methodId, amount, received);
    }

    private UUID captureCustomer(DeliveryOrder order) {
        Address address = null;
        if (order.getFulfillment() == FulfillmentType.DELIVERY) {
            address = new Address(order.getStreet(), order.getAddressNumber(), order.getComplement(),
                    order.getDistrict(), order.getCity(), order.getState(), order.getZipCode());
        }
        return customers.captureFromDelivery(order.getCustomerName(), order.getCustomerPhone(),
                order.getCustomerDocument(), address);
    }

    @Transactional(readOnly = true)
    public DeliveryResponses.LoyaltyBalance loyaltyByPhone(String phone) {
        String normalized = Normalizers.phone(phone);
        if (normalized == null) {
            throw new BusinessRuleException("Informe um telefone válido.");
        }
        LoyaltyProgram program = loyalty.program();
        return new DeliveryResponses.LoyaltyBalance(program.enabled(), loyalty.pointsByPhone(normalized),
                program.reaisPerPoint());
    }

    private PricedCart priceCart(Store store, FulfillmentType fulfillment, String zip, String couponCode,
                                 List<PublicCheckoutLine> lines, boolean strictAddress) {
        StoreSettings cfg = settings.requireSettings();
        if (fulfillment == FulfillmentType.DELIVERY && !cfg.isDeliveryEnabled()) {
            throw new BusinessRuleException("Esta loja não está recebendo delivery.");
        }
        if (fulfillment == FulfillmentType.PICKUP && !cfg.isPickupEnabled()) {
            throw new BusinessRuleException("Esta loja não está recebendo retiradas.");
        }
        if (lines == null || lines.isEmpty()) {
            throw new BusinessRuleException("Inclua ao menos um item.");
        }
        BigDecimal subtotal = BigDecimal.ZERO.setScale(2);
        boolean ageRestricted = false;
        for (PublicCheckoutLine line : lines) {
            CatalogPosQuery.PricedLine priced = catalog.requireSellable(line.variantId());
            ageRestricted = ageRestricted || priced.item().ageRestricted();
            Tab scratch = new Tab(store.getTenantId(), store.getId(), com.slsmart.dining.domain.TabType.DELIVERY,
                    "TMP", null, store.getId(), "tmp", null, null, 1, null);
            TabItem item = scratch.addItem(priced.item().variantId(), priced.item().productId(),
                    priced.item().displayName(), line.quantity(), priced.item().price(), line.notes(),
                    priced.item().sendToKitchen());
            applyAddons(item, priced, line.addonIds());
            subtotal = subtotal.add(item.getLineTotal());
        }
        DeliveryZone zone = null;
        BigDecimal deliveryFee = BigDecimal.ZERO.setScale(2);
        Integer eta = cfg.getPrepMinutes();
        BigDecimal minOrder = cfg.getMinOrderAmount();
        if (fulfillment == FulfillmentType.DELIVERY) {
            String compactZip = Normalizers.text(zip) == null ? "" : zip.replaceAll("\\D", "");
            if (strictAddress && compactZip.length() < 8) {
                throw new BusinessRuleException("Informe um CEP válido para entrega.");
            }
            zone = settings.matchZone(zip);
            if (zone == null) {
                throw new BusinessRuleException("Não entregamos neste CEP.");
            }
            deliveryFee = zone.getFee();
            eta = cfg.getPrepMinutes() + zone.getEtaMinutes();
            if (zone.getMinOrderAmount().compareTo(minOrder) > 0) {
                minOrder = zone.getMinOrderAmount();
            }
        }
        Coupon coupon = Normalizers.text(couponCode) == null ? null : settings.requireCoupon(couponCode);
        BigDecimal discount = coupon == null ? BigDecimal.ZERO.setScale(2)
                : coupon.discountOf(subtotal, clock.instant());
        BigDecimal serviceFee = cfg.getServiceFee();
        BigDecimal total = subtotal.subtract(discount).add(deliveryFee).add(serviceFee);
        if (subtotal.compareTo(minOrder) < 0) {
            throw new BusinessRuleException("Pedido mínimo: " + minOrder.toPlainString() + ".");
        }
        return new PricedCart(subtotal, discount, deliveryFee, serviceFee, total, minOrder, eta, zone, coupon,
                ageRestricted);
    }

    private void applyAddons(TabItem item, CatalogPosQuery.PricedLine priced, List<UUID> addonIds) {
        // Reaproveita a validação do lançamento de comanda via um item temporário.
        List<UUID> ids = addonIds == null ? List.of() : addonIds;
        Map<UUID, com.slsmart.catalog.domain.AddonGroup> byAddon = new HashMap<>();
        Map<UUID, Integer> selected = new HashMap<>();
        for (com.slsmart.catalog.domain.AddonGroup group : priced.groups()) {
            selected.put(group.getId(), 0);
            group.getOptions().forEach(option -> byAddon.put(option.getId(), group));
        }
        for (UUID addonId : ids) {
            com.slsmart.catalog.domain.AddonGroup group = byAddon.get(addonId);
            if (group == null) {
                throw new BusinessRuleException("Adicional não pertence a este produto.");
            }
            var addon = catalog.requireAddon(group, addonId);
            item.addAddon(addon.getId(), addon.getName(), addon.getPrice());
            selected.merge(group.getId(), 1, Integer::sum);
        }
        for (com.slsmart.catalog.domain.AddonGroup group : priced.groups()) {
            int count = selected.getOrDefault(group.getId(), 0);
            if (count < group.getMinSelect() || count > group.getMaxSelect()) {
                throw new BusinessRuleException("Selecione de " + group.getMinSelect() + " a " + group.getMaxSelect()
                        + " opção(ões) em \"" + group.getName() + "\".");
            }
        }
    }

    private void snapshotItems(DeliveryOrder order, Tab tab) {
        for (TabItem item : tab.getItems()) {
            DeliveryOrderItem line = order.addItem(item.getId(), item.getVariantId(), item.getProductId(),
                    item.getDisplayName(), item.getQuantity(), item.getUnitPrice(), item.getAddonTotal(),
                    item.getLineTotal(), item.getNotes(), item.isSendToKitchen());
            item.getAddons().forEach(addon -> line.addAddon(addon.getAddonId(), addon.getName(), addon.getPrice()));
        }
    }

    private void reserveStock(DeliveryOrder order) {
        List<LedgerCommand> commands = stockCommands(order, StockReason.RESERVE);
        if (!commands.isEmpty()) {
            ledger.applyAll(commands);
        }
    }

    private void consumeStock(DeliveryOrder order) {
        if (order.getStockState() != DeliveryStockState.RESERVED) {
            return;
        }
        List<LedgerCommand> release = stockCommands(order, StockReason.RELEASE);
        if (!release.isEmpty()) {
            ledger.applyAll(release);
            ledger.applyAll(stockCommands(order, StockReason.SALE));
        }
        order.markConsumed();
    }

    private void releaseStock(DeliveryOrder order) {
        if (order.getStockState() != DeliveryStockState.RESERVED) {
            return;
        }
        List<LedgerCommand> commands = stockCommands(order, StockReason.RELEASE);
        if (!commands.isEmpty()) {
            ledger.applyAll(commands);
        }
        order.markReleased();
    }

    private List<LedgerCommand> stockCommands(DeliveryOrder order, StockReason reason) {
        Map<UUID, BigDecimal> totals = new HashMap<>();
        for (DeliveryOrderItem item : order.getItems()) {
            List<UUID> addonIds = item.getAddons().stream().map(DeliveryOrderItemAddon::getAddonId).toList();
            for (CatalogPosQuery.StockImpact impact
                    : catalog.stockImpacts(item.getVariantId(), item.getQuantity(), addonIds)) {
                totals.merge(impact.variantId(), impact.quantity(), BigDecimal::add);
            }
        }
        List<LedgerCommand> commands = new ArrayList<>();
        totals.forEach((variantId, qty) -> commands.add(new LedgerCommand(order.getStoreId(), variantId, reason, qty,
                null, null, null, null, null, REF, order.getId())));
        return commands;
    }

    private void change(DeliveryOrder order, DeliveryStatus next, Instant at, String reason) {
        DeliveryStatus previous = order.getStatus();
        order.transition(next, at, reason);
        history.save(new DeliveryStatusHistory(order.getTenantId(), order.getId(), previous, next, reason, at, actor()));
    }

    private DeliveryResponses.Order saved(DeliveryOrder order, String action) {
        DeliveryOrder saved = orders.saveAndFlush(order);
        events.publishEvent(AuditEvent.of(action).entity(ENTITY, saved.getId()).build());
        publish(saved.getStoreId());
        return DeliveryResponses.order(saved, history.findByOrderIdOrderByCreatedAtAsc(saved.getId()));
    }

    private void notifyStore(Store store, DeliveryOrder order) {
        String destination = Normalizers.phone(store.getWhatsapp());
        if (destination != null) {
            events.publishEvent(new DeliveryNotifyEvent(order.getTenantId(), order.getStoreId(), order.getId(),
                    WhatsAppTemplates.STORE_NEW, destination));
        }
    }

    private void notifyCustomer(DeliveryOrder order, String template) {
        events.publishEvent(new DeliveryNotifyEvent(order.getTenantId(), order.getStoreId(), order.getId(),
                template, order.getCustomerPhone()));
    }

    private void publish(UUID storeId) {
        events.publishEvent(StoreRealtimeEvent.delivery(storeId, Map.of("type", "ORDERS")));
    }

    private DeliveryOrder load(UUID id) {
        return orders.findByIdAndStoreId(id, StoreContext.requireStoreId())
                .orElseThrow(() -> crossTenantGuard.notFound(ENTITY, id, RESOURCE));
    }

    private DeliveryOrder lock(UUID id) {
        return orders.lockById(id)
                .filter(order -> order.getStoreId().equals(StoreContext.requireStoreId()))
                .orElseThrow(() -> crossTenantGuard.notFound(ENTITY, id, RESOURCE));
    }

    private UUID actor() {
        return CurrentPrincipal.get().map(com.slsmart.shared.security.AuthenticatedPrincipal::subjectId)
                .orElse(null);
    }

    private String trackingCode() {
        return UUID.randomUUID().toString().replace("-", "").toUpperCase();
    }

    private static boolean samePhone(String stored, String informed) {
        String left = digits(stored);
        String right = digits(informed);
        if (left.length() < 10 || right.length() < 10) {
            return false;
        }
        return left.equals(right) || left.endsWith(right) || right.endsWith(left);
    }

    private static String digits(String value) {
        return value == null ? "" : value.replaceAll("\\D", "");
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

    private record PricedCart(BigDecimal subtotal, BigDecimal discount, BigDecimal deliveryFee, BigDecimal serviceFee,
                              BigDecimal total, BigDecimal minOrder, Integer etaMinutes, DeliveryZone zone,
                              Coupon coupon, boolean ageRestricted) {
    }
}
