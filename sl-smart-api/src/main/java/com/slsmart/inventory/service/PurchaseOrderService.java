package com.slsmart.inventory.service;

import com.slsmart.catalog.dto.PurchasePackaging;
import com.slsmart.catalog.dto.StockableVariant;
import com.slsmart.catalog.service.CatalogStockQuery;
import com.slsmart.finance.service.CustomerFinanceService;
import com.slsmart.inventory.domain.DocumentNumbers;
import com.slsmart.inventory.domain.PurchaseOrder;
import com.slsmart.inventory.domain.PurchaseOrderItem;
import com.slsmart.inventory.domain.PurchaseStatus;
import com.slsmart.inventory.domain.StockReason;
import com.slsmart.inventory.dto.PurchaseOrderRequest;
import com.slsmart.inventory.dto.PurchaseOrderResponse;
import com.slsmart.inventory.dto.ReceivePurchaseRequest;
import com.slsmart.inventory.repository.PurchaseOrderRepository;
import com.slsmart.shared.audit.AuditActions;
import com.slsmart.shared.audit.AuditEvent;
import com.slsmart.shared.domain.Versions;
import com.slsmart.shared.exception.BusinessRuleException;
import com.slsmart.shared.tenant.CrossTenantGuard;
import com.slsmart.shared.tenant.StoreContext;
import com.slsmart.shared.tenant.TenantContext;
import com.slsmart.shared.validation.Normalizers;
import com.slsmart.shared.web.PageResponse;
import com.slsmart.shared.web.Pageables;
import java.math.BigDecimal;
import java.time.Clock;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class PurchaseOrderService {

    static final String ENTITY = "PURCHASE_ORDER";
    static final String RESOURCE = "Pedido de compra";
    private static final Map<String, String> SORTS = Map.of("createdAt", "createdAt", "number", "number");

    private final PurchaseOrderRepository repository;
    private final SupplierService suppliers;
    private final CatalogStockQuery catalog;
    private final StockLedger ledger;
    private final StockQueryService queries;
    private final CustomerFinanceService finance;
    private final CrossTenantGuard crossTenantGuard;
    private final ApplicationEventPublisher events;
    private final Clock clock;
    private final VariantSupplierService variantSuppliers;

    public PurchaseOrderService(PurchaseOrderRepository repository, SupplierService suppliers,
                                CatalogStockQuery catalog, StockLedger ledger, StockQueryService queries,
                                CustomerFinanceService finance, CrossTenantGuard crossTenantGuard,
                                ApplicationEventPublisher events, Clock clock,
                                VariantSupplierService variantSuppliers) {
        this.variantSuppliers = variantSuppliers;
        this.repository = repository;
        this.suppliers = suppliers;
        this.catalog = catalog;
        this.ledger = ledger;
        this.queries = queries;
        this.finance = finance;
        this.crossTenantGuard = crossTenantGuard;
        this.events = events;
        this.clock = clock;
    }

    @Transactional(readOnly = true)
    public PageResponse<PurchaseOrderResponse> list(PurchaseStatus status, Pageable pageable) {
        UUID storeId = StoreContext.requireStoreId();
        Pageable page = Pageables.sanitize(pageable, SORTS, Sort.by(Sort.Direction.DESC, "createdAt"));
        Page<PurchaseOrder> result = status == null
                ? repository.findByStoreId(storeId, page)
                : repository.findByStoreIdAndStatus(storeId, status, page);
        return PageResponse.of(result, order -> InventoryResponses.purchase(order, null, id -> null));
    }

    @Transactional(readOnly = true)
    public PurchaseOrderResponse get(UUID id) {
        return toResponse(loadForStore(id));
    }

    @Transactional
    public PurchaseOrderResponse create(PurchaseOrderRequest request) {
        UUID tenantId = TenantContext.requireTenantId();
        UUID storeId = StoreContext.requireStoreId();
        var supplier = suppliers.requireActive(request.supplierId());
        PurchaseOrder order = new PurchaseOrder(tenantId, storeId, supplier.getId(), DocumentNumbers.next("PC", clock),
                request.expectedDate(), Normalizers.text(request.notes()));
        addItems(order, request.items());
        PurchaseOrderResponse response = toResponse(repository.saveAndFlush(order));
        events.publishEvent(AuditEvent.of(AuditActions.PURCHASE_ORDER_CREATED).entity(ENTITY, order.getId())
                .change(null, response).build());
        return response;
    }

    @Transactional
    public PurchaseOrderResponse update(UUID id, PurchaseOrderRequest request) {
        PurchaseOrder order = loadForStore(id);
        if (!order.draft()) {
            throw new BusinessRuleException("Somente pedidos em rascunho podem ser editados.");
        }
        Versions.ensure(order, request.version());
        var supplier = suppliers.requireActive(request.supplierId());
        order.replaceDraft(supplier.getId(), request.expectedDate(), Normalizers.text(request.notes()));
        repository.saveAndFlush(order);
        addItems(order, request.items());
        PurchaseOrderResponse response = toResponse(repository.saveAndFlush(order));
        events.publishEvent(AuditEvent.of(AuditActions.PURCHASE_ORDER_UPDATED).entity(ENTITY, id)
                .change(null, response).build());
        return response;
    }

    @Transactional
    public PurchaseOrderResponse send(UUID id) {
        PurchaseOrder order = loadForStore(id);
        if (!order.draft()) {
            throw new BusinessRuleException("Somente pedidos em rascunho podem ser enviados.");
        }
        order.send();
        PurchaseOrderResponse response = toResponse(repository.saveAndFlush(order));
        events.publishEvent(AuditEvent.of(AuditActions.PURCHASE_ORDER_SENT).entity(ENTITY, id).build());
        return response;
    }

    @Transactional
    public PurchaseOrderResponse receive(UUID id, ReceivePurchaseRequest request) {
        PurchaseOrder order = loadForStore(id);
        if (!order.receivable()) {
            throw new BusinessRuleException("Este pedido não pode receber mercadoria.");
        }
        if (order.draft()) {
            order.send();
        }
        Map<UUID, PurchaseOrderItem> byId = order.getItems().stream()
                .collect(Collectors.toMap(PurchaseOrderItem::getId, Function.identity()));
        BigDecimal payable = BigDecimal.ZERO.setScale(2);
        List<LedgerCommand> commands = request.items().stream().map(line -> {
            PurchaseOrderItem item = byId.get(line.itemId());
            if (item == null) {
                throw new BusinessRuleException("Item não pertence a este pedido.");
            }
            if (line.quantity().compareTo(item.remaining()) > 0) {
                throw new BusinessRuleException("Quantidade recebida maior que o saldo do item.");
            }
            item.receive(line.quantity());
            variantSuppliers.recordReceipt(order.getSupplierId(), item.getVariantId(), item.stockUnitCost());
            return new LedgerCommand(order.getStoreId(), item.getVariantId(), StockReason.PURCHASE,
                    item.stockQuantity(line.quantity()), item.stockUnitCost(), line.lotCode(), line.expiryDate(), null, order.getNumber(), ENTITY,
                    order.getId());
        }).toList();
        for (var line : request.items()) {
            PurchaseOrderItem item = byId.get(line.itemId());
            payable = payable.add(item.getUnitCost().multiply(line.quantity()).setScale(2, java.math.RoundingMode.HALF_UP));
        }
        ledger.applyAll(commands);
        order.refreshStatus();
        PurchaseOrderResponse response = toResponse(repository.saveAndFlush(order));
        finance.onPurchaseReceived(order, payable);
        events.publishEvent(AuditEvent.of(AuditActions.PURCHASE_ORDER_RECEIVED).entity(ENTITY, id)
                .change(null, response).build());
        return response;
    }

    @Transactional
    public PurchaseOrderResponse cancel(UUID id) {
        PurchaseOrder order = loadForStore(id);
        if (!order.cancellable()) {
            throw new BusinessRuleException("Somente pedidos sem recebimento podem ser cancelados.");
        }
        order.cancel();
        PurchaseOrderResponse response = toResponse(repository.saveAndFlush(order));
        events.publishEvent(AuditEvent.of(AuditActions.PURCHASE_ORDER_CANCELLED).entity(ENTITY, id).build());
        return response;
    }

    private void addItems(PurchaseOrder order, List<PurchaseOrderRequest.Item> items) {
        Set<UUID> seen = new HashSet<>();
        for (PurchaseOrderRequest.Item item : items) {
            if (!seen.add(item.variantId())) {
                throw new BusinessRuleException("Há itens repetidos no pedido.");
            }
            StockableVariant variant = catalog.requireTracked(item.variantId());
            if (Boolean.TRUE.equals(item.packaged())) {
                PurchasePackaging packaging = supplierPackaging(item.variantId(), order.getSupplierId())
                        .or(() -> catalog.packaging(item.variantId()))
                        .orElseThrow(() -> new BusinessRuleException("O produto \"" + variant.displayName()
                                + "\" não tem embalagem de compra cadastrada."));
                order.addItem(item.variantId(), item.quantity(), item.unitCost(), packaging.unit(),
                        packaging.factor());
            } else {
                order.addItem(item.variantId(), item.quantity(), item.unitCost());
            }
        }
    }

    /** Embalagem com que este fornecedor vende a variação (D-127); prevalece sobre a da variação. */
    private java.util.Optional<PurchasePackaging> supplierPackaging(UUID variantId, UUID supplierId) {
        return variantSuppliers.link(variantId, supplierId).filter(link -> link.packaged())
                .map(link -> new PurchasePackaging(link.getPurchaseUnit(), link.getPurchaseFactor(), null));
    }

    private PurchaseOrderResponse toResponse(PurchaseOrder order) {
        String supplierName = suppliers.load(order.getSupplierId()).getName();
        Map<UUID, String> names = queries.names(order.getItems().stream()
                .map(PurchaseOrderItem::getVariantId).collect(Collectors.toSet()));
        return InventoryResponses.purchase(order, supplierName, id -> names.getOrDefault(id, id.toString()));
    }

    private PurchaseOrder loadForStore(UUID id) {
        PurchaseOrder order = repository.findByIdAndTenantId(id, TenantContext.requireTenantId())
                .orElseThrow(() -> crossTenantGuard.notFound(ENTITY, id, RESOURCE));
        if (!order.getStoreId().equals(StoreContext.requireStoreId())) {
            throw crossTenantGuard.notFound(ENTITY, id, RESOURCE);
        }
        return order;
    }
}
