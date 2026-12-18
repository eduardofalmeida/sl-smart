package com.slsmart.sales.service;

import com.slsmart.cash.domain.CashSession;
import com.slsmart.cash.service.CashSessionService;
import com.slsmart.catalog.domain.Addon;
import com.slsmart.catalog.domain.AddonGroup;
import com.slsmart.catalog.dto.StoreItem;
import com.slsmart.catalog.service.CatalogPosQuery;
import com.slsmart.customers.domain.Customer;
import com.slsmart.customers.service.CustomerService;
import com.slsmart.finance.service.CustomerFinanceService;
import com.slsmart.identity.domain.AppUser;
import com.slsmart.inventory.domain.DocumentNumbers;
import com.slsmart.inventory.domain.StockReason;
import com.slsmart.inventory.service.LedgerCommand;
import com.slsmart.inventory.service.StockLedger;
import com.slsmart.sales.domain.Payment;
import com.slsmart.sales.domain.PaymentConfirmedBy;
import com.slsmart.sales.domain.PaymentKind;
import com.slsmart.sales.domain.PaymentStatus;
import com.slsmart.sales.domain.PaymentTransaction;
import com.slsmart.sales.domain.PaymentTransactionType;
import com.slsmart.sales.domain.Sale;
import com.slsmart.sales.domain.SaleItem;
import com.slsmart.sales.domain.SaleItemAddon;
import com.slsmart.sales.domain.SaleStatus;
import com.slsmart.sales.dto.CancelSaleRequest;
import com.slsmart.sales.dto.PaySaleRequest;
import com.slsmart.sales.dto.SaleItemRequest;
import com.slsmart.sales.dto.SalePaymentRequest;
import com.slsmart.sales.dto.SaleRequest;
import com.slsmart.sales.dto.SaleResponse;
import com.slsmart.sales.dto.ServiceCharge;
import com.slsmart.sales.dto.TabCloseLine;
import com.slsmart.sales.payments.PaymentProvider;
import com.slsmart.sales.repository.PaymentRepository;
import com.slsmart.sales.repository.PaymentTransactionRepository;
import com.slsmart.sales.repository.SaleRepository;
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
import java.math.BigDecimal;
import java.time.Clock;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class SaleService {

    static final String ENTITY = "SALE";
    static final String RESOURCE = "Venda";
    static final String REF_SALE = "SALE";
    private static final Map<String, String> SORTS = Map.of("createdAt", "createdAt", "number", "number");

    private final SaleRepository sales;
    private final PaymentRepository payments;
    private final PaymentTransactionRepository transactions;
    private final PaymentMethodService paymentMethods;
    private final CashSessionService cashSessions;
    private final CatalogPosQuery catalog;
    private final StockLedger ledger;
    private final PosOperatorService operators;
    private final IdempotencyService idempotency;
    private final CustomerService customers;
    private final CustomerFinanceService finance;
    private final PaymentProvider paymentProvider;
    private final CrossTenantGuard crossTenantGuard;
    private final ApplicationEventPublisher events;
    private final Clock clock;

    @SuppressWarnings("java:S107")
    public SaleService(SaleRepository sales, PaymentRepository payments, PaymentTransactionRepository transactions,
                       PaymentMethodService paymentMethods, CashSessionService cashSessions, CatalogPosQuery catalog,
                       StockLedger ledger, PosOperatorService operators, IdempotencyService idempotency,
                       CustomerService customers, CustomerFinanceService finance, PaymentProvider paymentProvider,
                       CrossTenantGuard crossTenantGuard, ApplicationEventPublisher events, Clock clock) {
        this.sales = sales;
        this.payments = payments;
        this.transactions = transactions;
        this.paymentMethods = paymentMethods;
        this.cashSessions = cashSessions;
        this.catalog = catalog;
        this.ledger = ledger;
        this.operators = operators;
        this.idempotency = idempotency;
        this.customers = customers;
        this.finance = finance;
        this.paymentProvider = paymentProvider;
        this.crossTenantGuard = crossTenantGuard;
        this.events = events;
        this.clock = clock;
    }

    @Transactional(readOnly = true)
    public PageResponse<SaleResponse> list(SaleStatus status, UUID sessionId, Pageable pageable) {
        UUID storeId = StoreContext.requireStoreId();
        Pageable page = Pageables.sanitize(pageable, SORTS, Sort.by(Sort.Direction.DESC, "createdAt"));
        var result = sessionId != null ? sales.findBySessionId(sessionId, page)
                : status == null ? sales.findByStoreId(storeId, page)
                : sales.findByStoreIdAndStatus(storeId, status, page);
        return PageResponse.of(result, SaleResponses::of);
    }

    @Transactional(readOnly = true)
    public SaleResponse get(UUID id) {
        return SaleResponses.of(load(id));
    }

    @Transactional
    public SaleResponse create(SaleRequest request, String idempotencyKey) {
        return idempotency.run(idempotencyKey, request, SaleResponse.class, "POST", "/api/v1/sales",
                () -> persistNew(request));
    }

    @Transactional
    public SaleResponse pay(UUID id, PaySaleRequest request, String idempotencyKey) {
        return idempotency.run(idempotencyKey, java.util.Map.of("saleId", id, "body", request), SaleResponse.class,
                "POST", "/api/v1/sales/" + id + "/pay", () -> persistPay(id, request));
    }

    @Transactional
    public SaleResponse completeFromTab(UUID tabId, List<TabCloseLine> lines, List<SalePaymentRequest> payments,
                                        BigDecimal discount, BigDecimal surcharge, UUID customerId,
                                        String customerDocument, String notes, String pin,
                                        ServiceCharge serviceCharge) {
        if (lines == null || lines.isEmpty()) {
            throw new BusinessRuleException("Informe ao menos um item para faturar.");
        }
        CashSession session = cashSessions.requireOpenForTab();
        cashSessions.lockOpenForSale(session.getId());
        AppUser user = operators.currentUser();
        UUID storeId = StoreContext.requireStoreId();
        Sale sale = new Sale(TenantContext.requireTenantId(), storeId, session.getId(),
                DocumentNumbers.next("V", clock), CurrentPrincipal.require().subjectId(),
                document(customerDocument), Normalizers.text(notes));
        attachCustomer(sale, customerId, customerDocument);
        sale.linkTab(tabId);
        addLockedItems(sale, lines);
        ServiceCharge charge = serviceCharge == null ? ServiceCharge.none() : serviceCharge;
        sale.applyServiceFee(charge.amount(), charge.waiterId());
        sale.applyTotals(discount, surcharge);
        operators.assertDiscount(user, sale.getDiscountAmount(), sale.getSubtotal(), pin);
        addPayments(sale, payments);
        sale.refreshPaymentState();
        applyStock(sale);
        Sale saved = sales.saveAndFlush(sale);
        recordCash(session, saved, false);
        finance.onSaleCompleted(saved);
        SaleResponse response = SaleResponses.of(saved);
        events.publishEvent(AuditEvent.of(AuditActions.SALE_COMPLETED).entity(ENTITY, saved.getId())
                .change(null, response).build());
        return response;
    }

    /**
     * Fecha o faturamento de um pedido delivery. O estoque já foi baixado pelo fluxo de reserva
     * ({@code RESERVE}/{@code RELEASE}/{@code SALE}); esta venda só registra financeiro.
     */
    @Transactional
    public SaleResponse completeFromDelivery(UUID tabId, List<TabCloseLine> lines, List<SalePaymentRequest> payments,
                                             BigDecimal discount, BigDecimal surcharge, UUID customerId,
                                             String customerDocument, String notes) {
        if (lines == null || lines.isEmpty()) {
            throw new BusinessRuleException("Informe ao menos um item para faturar.");
        }
        CashSession session = cashSessions.requireOpenForTab();
        cashSessions.lockOpenForSale(session.getId());
        UUID storeId = StoreContext.requireStoreId();
        Sale sale = new Sale(TenantContext.requireTenantId(), storeId, session.getId(),
                DocumentNumbers.next("V", clock), CurrentPrincipal.require().subjectId(),
                document(customerDocument), Normalizers.text(notes));
        attachCustomer(sale, customerId, customerDocument);
        sale.linkTab(tabId);
        addLockedItems(sale, lines);
        sale.applyTotals(discount, surcharge);
        addPayments(sale, payments);
        sale.getPayments().stream()
                .filter(payment -> payment.getKind() == PaymentKind.PIX
                        && payment.getStatus() == PaymentStatus.PENDING)
                .forEach(payment -> {
                    payment.confirm();
                    transactions.save(new PaymentTransaction(sale.getTenantId(), payment.getId(),
                            PaymentTransactionType.CONFIRM, "Confirmação no delivery",
                            PaymentConfirmedBy.DELIVERY));
                });
        sale.refreshPaymentState();
        sale.markStockApplied();
        Sale saved = sales.saveAndFlush(sale);
        recordCash(session, saved, false);
        finance.onSaleCompleted(saved);
        SaleResponse response = SaleResponses.of(saved);
        events.publishEvent(AuditEvent.of(AuditActions.SALE_COMPLETED).entity(ENTITY, saved.getId())
                .change(null, response).build());
        return response;
    }

    @Transactional
    public SaleResponse confirmPayment(UUID paymentId) {
        return confirmPaymentInternal(paymentId, PaymentConfirmedBy.OPERATOR, "Confirmação do operador");
    }

    @Transactional
    public SaleResponse confirmPaymentFromWebhook(UUID paymentId) {
        return confirmPaymentInternal(paymentId, PaymentConfirmedBy.WEBHOOK, "Confirmação via webhook PSP");
    }

    private SaleResponse confirmPaymentInternal(UUID paymentId, PaymentConfirmedBy confirmedBy, String notes) {
        Payment payment = payments.findByIdAndTenantId(paymentId, TenantContext.requireTenantId())
                .orElseThrow(() -> crossTenantGuard.notFound("PAYMENT", paymentId, "Pagamento"));
        Sale sale = payment.getSale();
        if (!sale.getStoreId().equals(StoreContext.requireStoreId())) {
            throw crossTenantGuard.notFound(ENTITY, sale.getId(), RESOURCE);
        }
        if (sale.cancelled()) {
            throw new BusinessRuleException("A venda está cancelada.");
        }
        if (payment.getStatus() == PaymentStatus.CONFIRMED) {
            return SaleResponses.of(sale);
        }
        cashSessions.lockOpenForSale(sale.getSessionId());
        payment.confirm();
        transactions.save(new PaymentTransaction(sale.getTenantId(), payment.getId(), PaymentTransactionType.CONFIRM,
                notes, confirmedBy));
        sale.refreshPaymentState();
        Sale saved = sales.saveAndFlush(sale);
        finance.onSaleCompleted(saved);
        SaleResponse response = SaleResponses.of(saved);
        events.publishEvent(AuditEvent.of(AuditActions.PAYMENT_CONFIRMED).entity("PAYMENT", paymentId)
                .change(null, response).build());
        return response;
    }

    @Transactional
    public SaleResponse cancel(UUID id, CancelSaleRequest request) {
        Sale sale = load(id);
        AppUser user = operators.currentUser();
        if (sale.getStatus() == SaleStatus.SUSPENDED) {
            operators.requirePin(user, request.pin());
        } else {
            operators.assertCancelCompleted(user, request.pin());
            cashSessions.lockOpenForSale(sale.getSessionId());
        }
        boolean restoreStock = sale.isStockApplied();
        BigDecimal cashToRefund = confirmedCash(sale);
        sale.cancel(clock.instant(), CurrentPrincipal.require().subjectId(), request.reason().trim());
        if (restoreStock) {
            applyStockReturn(sale);
        }
        Sale saved = sales.saveAndFlush(sale);
        finance.onSaleCancelled(saved);
        if (cashToRefund.signum() > 0) {
            cashSessions.recordSaleCash(saved.getSessionId(), cashToRefund, saved.getId(), true);
        }
        SaleResponse response = SaleResponses.of(saved);
        events.publishEvent(AuditEvent.of(AuditActions.SALE_CANCELLED).entity(ENTITY, id)
                .reason(request.reason()).change(null, response).build());
        return response;
    }

    private SaleResponse persistPay(UUID id, PaySaleRequest request) {
        Sale sale = load(id);
        if (sale.getStatus() != SaleStatus.SUSPENDED) {
            throw new BusinessRuleException("Somente venda suspensa aceita pagamento nesta operação.");
        }
        CashSession session = cashSessions.lockOpenForSale(sale.getSessionId());
        addPayments(sale, request.payments());
        sale.refreshPaymentState();
        applyStock(sale);
        Sale saved = sales.saveAndFlush(sale);
        recordCash(session, saved, false);
        finance.onSaleCompleted(saved);
        SaleResponse response = SaleResponses.of(saved);
        events.publishEvent(AuditEvent.of(AuditActions.SALE_COMPLETED).entity(ENTITY, saved.getId())
                .change(null, response).build());
        return response;
    }

    private SaleResponse persistNew(SaleRequest request) {
        CashSession session = cashSessions.requireOpenForSale();
        cashSessions.lockOpenForSale(session.getId());
        AppUser user = operators.currentUser();
        UUID storeId = StoreContext.requireStoreId();
        Sale sale = new Sale(TenantContext.requireTenantId(), storeId, session.getId(),
                DocumentNumbers.next("V", clock), CurrentPrincipal.require().subjectId(),
                document(request.customerDocument()), Normalizers.text(request.notes()));
        attachCustomer(sale, request.customerId(), request.customerDocument());
        addItems(sale, request.items());
        sale.applyTotals(request.discountAmount(), request.surchargeAmount());
        operators.assertDiscount(user, sale.getDiscountAmount(), sale.getSubtotal(), request.pin());
        if (request.payments() != null && !request.payments().isEmpty()) {
            addPayments(sale, request.payments());
            sale.refreshPaymentState();
            applyStock(sale);
        }
        Sale saved = sales.saveAndFlush(sale);
        if (request.payments() != null && !request.payments().isEmpty()) {
            recordCash(session, saved, false);
            finance.onSaleCompleted(saved);
        }
        SaleResponse response = SaleResponses.of(saved);
        String action = saved.getStatus() == SaleStatus.SUSPENDED ? AuditActions.SALE_CREATED : AuditActions.SALE_COMPLETED;
        events.publishEvent(AuditEvent.of(action).entity(ENTITY, saved.getId()).change(null, response).build());
        return response;
    }

    private void addItems(Sale sale, List<SaleItemRequest> items) {
        for (SaleItemRequest line : items) {
            CatalogPosQuery.PricedLine priced = catalog.requireSellable(line.variantId());
            StoreItem item = priced.item();
            SaleItem saleItem = sale.addItem(item.variantId(), item.productId(), item.displayName(), line.quantity(),
                    item.price(), Normalizers.text(line.notes()));
            applyAddons(saleItem, priced.groups(), line.addonIds() == null ? List.of() : line.addonIds());
        }
        if (sale.getItems().isEmpty()) {
            throw new BusinessRuleException("Informe ao menos um item.");
        }
    }

    private void applyAddons(SaleItem saleItem, List<AddonGroup> groups, List<UUID> addonIds) {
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
            saleItem.addAddon(addon.getId(), addon.getName(), addon.getPrice());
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

    private void addLockedItems(Sale sale, List<TabCloseLine> lines) {
        for (TabCloseLine line : lines) {
            SaleItem saleItem = sale.addItem(line.variantId(), line.productId(), line.displayName(), line.quantity(),
                    line.lockedUnitPrice(), Normalizers.text(line.notes()));
            List<TabCloseLine.LockedAddon> locked = line.lockedAddons() == null ? List.of() : line.lockedAddons();
            for (TabCloseLine.LockedAddon addon : locked) {
                saleItem.addAddon(addon.addonId(), addon.name(), addon.price());
            }
        }
        if (sale.getItems().isEmpty()) {
            throw new BusinessRuleException("Informe ao menos um item.");
        }
    }

    private void addPayments(Sale sale, List<SalePaymentRequest> requests) {
        for (SalePaymentRequest line : requests) {
            Payment payment = sale.addPayment(paymentMethods.requireActive(line.paymentMethodId()), line.amount(),
                    line.receivedAmount());
            if (payment.getStatus() == PaymentStatus.PENDING) {
                paymentProvider.registerCharge(payment);
            }
        }
    }

    private void applyStock(Sale sale) {
        if (sale.isStockApplied()) {
            return;
        }
        List<LedgerCommand> commands = stockCommands(sale, StockReason.SALE);
        if (!commands.isEmpty()) {
            sale.addStockWarnings(ledger.applySale(sale.getStoreId(), commands));
        }
        sale.markStockApplied();
    }

    private void applyStockReturn(Sale sale) {
        List<LedgerCommand> commands = stockCommands(sale, StockReason.SALE_RETURN);
        if (!commands.isEmpty()) {
            ledger.applyAll(commands);
        }
    }

    private List<LedgerCommand> stockCommands(Sale sale, StockReason reason) {
        Map<UUID, BigDecimal> totals = new HashMap<>();
        for (SaleItem item : sale.getItems()) {
            List<UUID> addonIds = item.getAddons().stream().map(SaleItemAddon::getAddonId).toList();
            for (CatalogPosQuery.StockImpact impact
                    : catalog.stockImpacts(item.getVariantId(), item.getQuantity(), addonIds)) {
                totals.merge(impact.variantId(), impact.quantity(), BigDecimal::add);
            }
        }
        List<LedgerCommand> commands = new ArrayList<>();
        totals.forEach((variantId, quantity) -> commands.add(new LedgerCommand(sale.getStoreId(), variantId, reason,
                quantity, null, null, null, null, null, REF_SALE, sale.getId())));
        return commands;
    }

    private void recordCash(CashSession session, Sale sale, boolean refund) {
        BigDecimal cash = confirmedCash(sale);
        cashSessions.recordSaleCash(session.getId(), cash, sale.getId(), refund);
    }

    private static BigDecimal confirmedCash(Sale sale) {
        return sale.getPayments().stream()
                .filter(payment -> payment.getKind() == PaymentKind.CASH && payment.getStatus() == PaymentStatus.CONFIRMED)
                .map(Payment::getAmount)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    private Sale load(UUID id) {
        return sales.findByIdAndStoreId(id, StoreContext.requireStoreId())
                .orElseThrow(() -> crossTenantGuard.notFound(ENTITY, id, RESOURCE));
    }

    private void attachCustomer(Sale sale, UUID customerId, String document) {
        if (customerId == null) {
            return;
        }
        Customer customer = customers.requireActive(customerId);
        sale.assignCustomer(customer.getId(), document == null ? customer.getDocument() : document(document));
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
