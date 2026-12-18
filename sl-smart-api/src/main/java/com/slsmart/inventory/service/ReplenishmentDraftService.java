package com.slsmart.inventory.service;

import com.slsmart.catalog.dto.StockableVariant;
import com.slsmart.catalog.service.CatalogStockQuery;
import com.slsmart.inventory.domain.PurchaseStatus;
import com.slsmart.inventory.domain.VariantSupplier;
import com.slsmart.inventory.dto.PurchaseOrderRequest;
import com.slsmart.inventory.dto.PurchaseOrderResponse;
import com.slsmart.inventory.dto.ReplenishmentDraftRequest;
import com.slsmart.inventory.dto.ReplenishmentDraftResponse;
import com.slsmart.inventory.repository.PurchaseOrderRepository;
import com.slsmart.inventory.repository.StockBalanceRepository;
import com.slsmart.shared.audit.AuditActions;
import com.slsmart.shared.audit.AuditEvent;
import com.slsmart.shared.tenant.StoreContext;
import com.slsmart.shared.tenant.TenantContext;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Gera pedidos de compra em rascunho a partir da reposição (D-127): um pedido por fornecedor preferido, com a
 * quantidade que completa o estoque-alvo. Nada é enviado ao fornecedor; o gerente revisa e envia.
 */
@Service
public class ReplenishmentDraftService {

    static final String NOTES = "Gerado pela reposição";
    private static final Set<PurchaseStatus> OPEN = EnumSet.of(PurchaseStatus.DRAFT, PurchaseStatus.SENT,
            PurchaseStatus.PARTIALLY_RECEIVED);

    private final StockBalanceRepository balances;
    private final PurchaseOrderRepository orders;
    private final VariantSupplierService links;
    private final SupplierService suppliers;
    private final CatalogStockQuery catalog;
    private final PurchaseOrderService purchaseOrders;
    private final ApplicationEventPublisher events;

    @SuppressWarnings("java:S107")
    public ReplenishmentDraftService(StockBalanceRepository balances, PurchaseOrderRepository orders,
                                     VariantSupplierService links, SupplierService suppliers,
                                     CatalogStockQuery catalog, PurchaseOrderService purchaseOrders,
                                     ApplicationEventPublisher events) {
        this.balances = balances;
        this.orders = orders;
        this.links = links;
        this.suppliers = suppliers;
        this.catalog = catalog;
        this.purchaseOrders = purchaseOrders;
        this.events = events;
    }

    @Transactional
    public ReplenishmentDraftResponse create(ReplenishmentDraftRequest request) {
        UUID tenantId = TenantContext.requireTenantId();
        UUID storeId = StoreContext.requireStoreId();
        Set<UUID> wanted = request == null || request.variantIds() == null || request.variantIds().isEmpty() ? null
                : new HashSet<>(request.variantIds());
        Map<UUID, BigDecimal> suggested = new LinkedHashMap<>();
        Map<UUID, String> names = new LinkedHashMap<>();
        for (Object[] row : balances.replenishmentRows(tenantId, storeId)) {
            UUID variantId = row[0] instanceof UUID id ? id : UUID.fromString(row[0].toString());
            if (wanted != null && !wanted.contains(variantId)) {
                continue;
            }
            BigDecimal qty = new BigDecimal(row[3].toString());
            BigDecimal amount = ReplenishmentMath.suggested(qty, new BigDecimal(row[4].toString()));
            names.put(variantId, row[2] == null ? String.valueOf(row[1]) : row[1] + " — " + row[2]);
            if (amount.signum() > 0) {
                suggested.put(variantId, amount);
            }
        }
        List<ReplenishmentDraftResponse.Skipped> skipped = new ArrayList<>();
        if (wanted != null) {
            wanted.stream().filter(id -> !suggested.containsKey(id))
                    .forEach(id -> skipped.add(new ReplenishmentDraftResponse.Skipped(id, names.get(id),
                            "Não está abaixo do mínimo.")));
        }
        if (suggested.isEmpty()) {
            return new ReplenishmentDraftResponse(List.of(), skipped);
        }
        Set<UUID> inOrder = new HashSet<>(orders.variantsInOpenOrders(storeId, OPEN, suggested.keySet()));
        Map<UUID, VariantSupplier> preferred = links.preferred(suggested.keySet());
        Set<UUID> activeSuppliers = suppliers.activeNames().stream().map(SupplierService.SupplierName::id)
                .collect(Collectors.toSet());
        Map<UUID, StockableVariant> variants = catalog.findByIds(suggested.keySet()).stream()
                .collect(Collectors.toMap(StockableVariant::variantId, Function.identity()));
        Map<UUID, List<PurchaseOrderRequest.Item>> bySupplier = new LinkedHashMap<>();
        suggested.forEach((variantId, amount) -> {
            VariantSupplier link = preferred.get(variantId);
            String reason = inOrder.contains(variantId) ? "Já está em um pedido de compra aberto."
                    : link == null ? "Sem fornecedor preferido."
                    : !activeSuppliers.contains(link.getSupplierId()) ? "O fornecedor preferido está inativo."
                    : null;
            if (reason != null) {
                skipped.add(new ReplenishmentDraftResponse.Skipped(variantId, names.get(variantId), reason));
                return;
            }
            bySupplier.computeIfAbsent(link.getSupplierId(), id -> new ArrayList<>())
                    .add(item(variantId, amount, link, variants.get(variantId)));
        });
        List<PurchaseOrderResponse> created = new ArrayList<>();
        bySupplier.forEach((supplierId, items) -> created.add(purchaseOrders.create(
                new PurchaseOrderRequest(supplierId, null, NOTES, items, null))));
        if (!created.isEmpty()) {
            events.publishEvent(AuditEvent.of(AuditActions.REPLENISHMENT_DRAFTS_CREATED).entity("STORE", storeId)
                    .change(null, Map.of("orders", created.stream().map(PurchaseOrderResponse::number).toList(),
                            "skipped", skipped.size()))
                    .build());
        }
        return new ReplenishmentDraftResponse(created, skipped);
    }

    /**
     * Linha do rascunho: na embalagem do fornecedor arredonda para caixas inteiras; o custo parte do último custo
     * recebido desse fornecedor, ou do custo do cadastro.
     */
    static PurchaseOrderRequest.Item item(UUID variantId, BigDecimal amount, VariantSupplier link,
                                          StockableVariant variant) {
        BigDecimal unitCost = link.getLastCost() != null ? link.getLastCost()
                : variant != null && variant.costPrice() != null ? variant.costPrice() : BigDecimal.ZERO;
        if (link.packaged()) {
            BigDecimal boxes = amount.divide(link.getPurchaseFactor(), 0, RoundingMode.CEILING);
            return new PurchaseOrderRequest.Item(variantId, boxes.max(BigDecimal.ONE),
                    unitCost.multiply(link.getPurchaseFactor()).setScale(2, RoundingMode.HALF_UP), true);
        }
        return new PurchaseOrderRequest.Item(variantId, amount.setScale(3, RoundingMode.HALF_UP),
                unitCost.setScale(2, RoundingMode.HALF_UP), null);
    }
}
