package com.slsmart.inventory.service;

import com.slsmart.inventory.domain.DocumentNumbers;
import com.slsmart.inventory.domain.StockReason;
import com.slsmart.inventory.domain.StockTransfer;
import com.slsmart.inventory.domain.TransferStatus;
import com.slsmart.inventory.dto.TransferRequest;
import com.slsmart.inventory.dto.TransferResponse;
import com.slsmart.inventory.repository.StockTransferRepository;
import com.slsmart.shared.audit.AuditActions;
import com.slsmart.shared.audit.AuditEvent;
import com.slsmart.shared.exception.ApiException;
import com.slsmart.shared.exception.BusinessRuleException;
import com.slsmart.shared.exception.ErrorCode;
import com.slsmart.shared.security.CurrentPrincipal;
import com.slsmart.shared.tenant.CrossTenantGuard;
import com.slsmart.shared.tenant.StoreContext;
import com.slsmart.shared.tenant.TenantContext;
import com.slsmart.shared.validation.Normalizers;
import com.slsmart.shared.web.PageResponse;
import com.slsmart.shared.web.Pageables;
import com.slsmart.tenant.service.StoreService;
import java.time.Clock;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class StockTransferService {

    static final String ENTITY = "STOCK_TRANSFER";
    static final String RESOURCE = "Transferência";
    private static final Map<String, String> SORTS = Map.of("createdAt", "createdAt", "number", "number");

    private final StockTransferRepository repository;
    private final StockLedger ledger;
    private final StockQueryService queries;
    private final StoreService storeService;
    private final CrossTenantGuard crossTenantGuard;
    private final ApplicationEventPublisher events;
    private final Clock clock;

    public StockTransferService(StockTransferRepository repository, StockLedger ledger, StockQueryService queries,
                                StoreService storeService, CrossTenantGuard crossTenantGuard,
                                ApplicationEventPublisher events, Clock clock) {
        this.repository = repository;
        this.ledger = ledger;
        this.queries = queries;
        this.storeService = storeService;
        this.crossTenantGuard = crossTenantGuard;
        this.events = events;
        this.clock = clock;
    }

    @Transactional(readOnly = true)
    public PageResponse<TransferResponse> list(TransferStatus status, Pageable pageable) {
        UUID tenantId = TenantContext.requireTenantId();
        UUID storeId = StoreContext.requireStoreId();
        Pageable page = Pageables.sanitize(pageable, SORTS, Sort.by(Sort.Direction.DESC, "createdAt"));
        Page<StockTransfer> result = repository.search(tenantId, storeId, status, page);
        Map<UUID, String> stores = namesOf(result.getContent().stream()
                .flatMap(t -> List.of(t.getOriginStoreId(), t.getDestinationStoreId()).stream())
                .collect(Collectors.toSet()));
        return PageResponse.of(result, transfer -> InventoryResponses.transfer(transfer, stores, id -> null));
    }

    @Transactional(readOnly = true)
    public TransferResponse get(UUID id) {
        return toResponse(load(id));
    }

    @Transactional
    public TransferResponse create(TransferRequest request) {
        UUID tenantId = TenantContext.requireTenantId();
        UUID origin = StoreContext.requireStoreId();
        UUID destination = request.destinationStoreId();
        if (origin.equals(destination)) {
            throw new BusinessRuleException("A loja de destino deve ser diferente da origem.");
        }
        storeService.requireStoresOfTenant(tenantId, List.of(destination));
        if (!storeService.isActiveStore(destination)) {
            throw new BusinessRuleException("A loja de destino está inativa.");
        }
        if (!CurrentPrincipal.require().storeIds().contains(destination)) {
            throw new ApiException(ErrorCode.STORE_ACCESS_DENIED, "Você não tem acesso à loja de destino.");
        }
        Set<UUID> variants = new HashSet<>();
        for (TransferRequest.Item item : request.items()) {
            if (!variants.add(item.variantId())) {
                throw new BusinessRuleException("Há itens repetidos na transferência.");
            }
        }
        StockTransfer transfer = new StockTransfer(tenantId, DocumentNumbers.next("TR", clock), origin, destination,
                Normalizers.text(request.notes()));
        for (TransferRequest.Item item : request.items()) {
            transfer.addItem(item.variantId(), item.quantity(), item.lotId());
        }
        List<LedgerCommand> outbound = request.items().stream()
                .map(item -> new LedgerCommand(origin, item.variantId(), StockReason.TRANSFER_OUT, item.quantity(),
                        null, null, null, item.lotId(), transfer.getNumber(), ENTITY, transfer.getId()))
                .toList();
        ledger.applyAll(outbound);
        TransferResponse response = toResponse(repository.saveAndFlush(transfer));
        events.publishEvent(AuditEvent.of(AuditActions.STOCK_TRANSFER_CREATED).entity(ENTITY, transfer.getId())
                .change(null, response).build());
        return response;
    }

    @Transactional
    public TransferResponse receive(UUID id) {
        StockTransfer transfer = load(id);
        UUID storeId = StoreContext.requireStoreId();
        if (!transfer.getDestinationStoreId().equals(storeId)) {
            throw new BusinessRuleException("Receba a transferência na loja de destino.");
        }
        if (!transfer.inTransit()) {
            throw new BusinessRuleException("Somente transferências em trânsito podem ser recebidas.");
        }
        List<LedgerCommand> inbound = transfer.getItems().stream()
                .map(item -> new LedgerCommand(storeId, item.getVariantId(), StockReason.TRANSFER_IN, item.getQuantity(),
                        null, null, null, null, transfer.getNumber(), ENTITY, transfer.getId()))
                .toList();
        ledger.applyAll(inbound);
        transfer.receive();
        TransferResponse response = toResponse(repository.saveAndFlush(transfer));
        events.publishEvent(AuditEvent.of(AuditActions.STOCK_TRANSFER_RECEIVED).entity(ENTITY, id)
                .change(null, response).build());
        return response;
    }

    @Transactional
    public TransferResponse cancel(UUID id) {
        StockTransfer transfer = load(id);
        UUID storeId = StoreContext.requireStoreId();
        if (!transfer.getOriginStoreId().equals(storeId)) {
            throw new BusinessRuleException("Cancele a transferência na loja de origem.");
        }
        if (!transfer.inTransit()) {
            throw new BusinessRuleException("Somente transferências em trânsito podem ser canceladas.");
        }
        List<LedgerCommand> restore = transfer.getItems().stream()
                .map(item -> new LedgerCommand(storeId, item.getVariantId(), StockReason.TRANSFER_IN, item.getQuantity(),
                        null, null, null, null, transfer.getNumber(), ENTITY, transfer.getId()))
                .toList();
        ledger.applyAll(restore);
        transfer.cancel();
        TransferResponse response = toResponse(repository.saveAndFlush(transfer));
        events.publishEvent(AuditEvent.of(AuditActions.STOCK_TRANSFER_CANCELLED).entity(ENTITY, id)
                .change(null, response).build());
        return response;
    }

    private TransferResponse toResponse(StockTransfer transfer) {
        Map<UUID, String> stores = namesOf(Set.of(transfer.getOriginStoreId(), transfer.getDestinationStoreId()));
        Map<UUID, String> variants = queries.names(transfer.getItems().stream()
                .map(item -> item.getVariantId()).collect(Collectors.toSet()));
        return InventoryResponses.transfer(transfer, stores,
                id -> variants.getOrDefault(id, id.toString()));
    }

    private Map<UUID, String> namesOf(Set<UUID> ids) {
        return InventoryResponses.storeNames(storeService.summaries(TenantContext.requireTenantId(), ids));
    }

    private StockTransfer load(UUID id) {
        return repository.findByIdAndTenantId(id, TenantContext.requireTenantId())
                .orElseThrow(() -> crossTenantGuard.notFound(ENTITY, id, RESOURCE));
    }
}
