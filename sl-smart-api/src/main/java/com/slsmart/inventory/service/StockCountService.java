package com.slsmart.inventory.service;

import com.slsmart.inventory.domain.CountStatus;
import com.slsmart.inventory.domain.DocumentNumbers;
import com.slsmart.inventory.domain.StockBalance;
import com.slsmart.inventory.domain.StockCount;
import com.slsmart.inventory.domain.StockCountItem;
import com.slsmart.inventory.domain.StockReason;
import com.slsmart.inventory.dto.CountRequest;
import com.slsmart.inventory.dto.CountResponse;
import com.slsmart.catalog.service.CatalogStockQuery;
import com.slsmart.inventory.repository.StockBalanceRepository;
import com.slsmart.inventory.repository.StockCountRepository;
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
import java.util.ArrayList;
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
public class StockCountService {

    static final String ENTITY = "STOCK_COUNT";
    static final String RESOURCE = "Inventário";
    private static final Map<String, String> SORTS = Map.of("createdAt", "createdAt", "number", "number");

    private final StockCountRepository repository;
    private final StockBalanceRepository balances;
    private final StockLedger ledger;
    private final StockQueryService queries;
    private final CatalogStockQuery catalog;
    private final CrossTenantGuard crossTenantGuard;
    private final ApplicationEventPublisher events;
    private final Clock clock;

    public StockCountService(StockCountRepository repository, StockBalanceRepository balances, StockLedger ledger,
                             StockQueryService queries, CatalogStockQuery catalog, CrossTenantGuard crossTenantGuard,
                             ApplicationEventPublisher events, Clock clock) {
        this.repository = repository;
        this.balances = balances;
        this.ledger = ledger;
        this.queries = queries;
        this.catalog = catalog;
        this.crossTenantGuard = crossTenantGuard;
        this.events = events;
        this.clock = clock;
    }

    @Transactional(readOnly = true)
    public PageResponse<CountResponse> list(CountStatus status, Pageable pageable) {
        UUID storeId = StoreContext.requireStoreId();
        Pageable page = Pageables.sanitize(pageable, SORTS, Sort.by(Sort.Direction.DESC, "createdAt"));
        Page<StockCount> result = status == null
                ? repository.findByStoreId(storeId, page)
                : repository.findByStoreIdAndStatus(storeId, status, page);
        return PageResponse.of(result, count -> InventoryResponses.count(count, id -> null));
    }

    @Transactional(readOnly = true)
    public CountResponse get(UUID id) {
        return toResponse(loadForStore(id));
    }

    @Transactional
    public CountResponse create(CountRequest request) {
        UUID tenantId = TenantContext.requireTenantId();
        UUID storeId = StoreContext.requireStoreId();
        StockCount count = new StockCount(tenantId, storeId, DocumentNumbers.next("INV", clock),
                Normalizers.text(request.notes()));
        fillItems(count, storeId, request.items());
        CountResponse response = toResponse(repository.saveAndFlush(count));
        events.publishEvent(AuditEvent.of(AuditActions.STOCK_COUNT_CREATED).entity(ENTITY, count.getId())
                .change(null, response).build());
        return response;
    }

    @Transactional
    public CountResponse update(UUID id, CountRequest request) {
        StockCount count = loadForStore(id);
        if (!count.draft()) {
            throw new BusinessRuleException("Somente inventários em rascunho podem ser editados.");
        }
        Versions.ensure(count, request.version());
        count.updateDraft(Normalizers.text(request.notes()));
        count.replaceItems(new ArrayList<>());
        repository.saveAndFlush(count);
        fillItems(count, count.getStoreId(), request.items());
        CountResponse response = toResponse(repository.saveAndFlush(count));
        events.publishEvent(AuditEvent.of(AuditActions.STOCK_COUNT_UPDATED).entity(ENTITY, id)
                .change(null, response).build());
        return response;
    }

    @Transactional
    public CountResponse apply(UUID id) {
        StockCount count = loadForStore(id);
        if (!count.draft()) {
            throw new BusinessRuleException("Somente inventários em rascunho podem ser aplicados.");
        }
        List<LedgerCommand> commands = new ArrayList<>();
        Map<UUID, StockBalance> current = balances.findByStoreIdAndVariantIdIn(count.getStoreId(),
                count.getItems().stream().map(StockCountItem::getVariantId).toList()).stream()
                .collect(Collectors.toMap(StockBalance::getVariantId, Function.identity()));
        for (StockCountItem item : count.getItems()) {
            if (item.getCountedQuantity() == null) {
                throw new BusinessRuleException("Informe a quantidade contada de todos os itens.");
            }
            catalog.requireTracked(item.getVariantId());
            BigDecimal onHand = current.get(item.getVariantId()) == null
                    ? BigDecimal.ZERO : current.get(item.getVariantId()).getQuantity();
            BigDecimal delta = item.getCountedQuantity().subtract(onHand);
            if (delta.compareTo(BigDecimal.ZERO) == 0) {
                continue;
            }
            StockReason reason = delta.compareTo(BigDecimal.ZERO) > 0 ? StockReason.COUNT_IN : StockReason.COUNT_OUT;
            commands.add(new LedgerCommand(count.getStoreId(), item.getVariantId(), reason, delta.abs(), null, null,
                    null, null, count.getNumber(), ENTITY, count.getId()));
        }
        if (!commands.isEmpty()) {
            ledger.applyAll(commands);
        }
        count.apply(clock.instant());
        CountResponse response = toResponse(repository.saveAndFlush(count));
        events.publishEvent(AuditEvent.of(AuditActions.STOCK_COUNT_APPLIED).entity(ENTITY, id)
                .change(null, response).build());
        return response;
    }

    @Transactional
    public CountResponse cancel(UUID id) {
        StockCount count = loadForStore(id);
        if (!count.draft()) {
            throw new BusinessRuleException("Somente inventários em rascunho podem ser cancelados.");
        }
        count.cancel();
        CountResponse response = toResponse(repository.saveAndFlush(count));
        events.publishEvent(AuditEvent.of(AuditActions.STOCK_COUNT_CANCELLED).entity(ENTITY, id).build());
        return response;
    }

    private void fillItems(StockCount count, UUID storeId, List<CountRequest.Item> items) {
        Set<UUID> seen = new HashSet<>();
        Map<UUID, StockBalance> current = balances.findByStoreIdAndVariantIdIn(storeId,
                items.stream().map(CountRequest.Item::variantId).toList()).stream()
                .collect(Collectors.toMap(StockBalance::getVariantId, Function.identity()));
        for (CountRequest.Item item : items) {
            if (!seen.add(item.variantId())) {
                throw new BusinessRuleException("Há itens repetidos no inventário.");
            }
            catalog.requireTracked(item.variantId());
            BigDecimal expected = current.get(item.variantId()) == null
                    ? BigDecimal.ZERO.setScale(3) : current.get(item.variantId()).getQuantity();
            count.addItem(item.variantId(), expected, item.countedQuantity());
        }
    }

    private CountResponse toResponse(StockCount count) {
        Map<UUID, String> names = queries.names(count.getItems().stream()
                .map(StockCountItem::getVariantId).collect(Collectors.toSet()));
        return InventoryResponses.count(count, id -> names.getOrDefault(id, id.toString()));
    }

    private StockCount loadForStore(UUID id) {
        StockCount count = repository.findByIdAndTenantId(id, TenantContext.requireTenantId())
                .orElseThrow(() -> crossTenantGuard.notFound(ENTITY, id, RESOURCE));
        if (!count.getStoreId().equals(StoreContext.requireStoreId())) {
            throw crossTenantGuard.notFound(ENTITY, id, RESOURCE);
        }
        return count;
    }

}
