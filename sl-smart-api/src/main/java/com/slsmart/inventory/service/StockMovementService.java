package com.slsmart.inventory.service;

import com.slsmart.inventory.domain.StockMovement;
import com.slsmart.inventory.domain.StockReason;
import com.slsmart.inventory.dto.MovementRequest;
import com.slsmart.inventory.dto.MovementResponse;
import com.slsmart.inventory.repository.StockMovementRepository;
import com.slsmart.shared.audit.AuditActions;
import com.slsmart.shared.audit.AuditEvent;
import com.slsmart.shared.exception.BusinessRuleException;
import com.slsmart.shared.tenant.StoreContext;
import com.slsmart.shared.web.PageResponse;
import com.slsmart.shared.web.Pageables;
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
public class StockMovementService {

    private static final Map<String, String> SORTS = Map.of("createdAt", "createdAt");

    private final StockLedger ledger;
    private final StockMovementRepository movements;
    private final StockQueryService queries;
    private final ApplicationEventPublisher events;

    public StockMovementService(StockLedger ledger, StockMovementRepository movements, StockQueryService queries,
                                ApplicationEventPublisher events) {
        this.ledger = ledger;
        this.movements = movements;
        this.queries = queries;
        this.events = events;
    }

    @Transactional(readOnly = true)
    public PageResponse<MovementResponse> list(UUID variantId, StockReason reason, Pageable pageable) {
        UUID storeId = StoreContext.requireStoreId();
        Pageable page = Pageables.sanitize(pageable, SORTS, Sort.by(Sort.Direction.DESC, "createdAt"));
        Page<StockMovement> result;
        if (variantId != null && reason != null) {
            result = movements.findByStoreIdAndVariantIdAndReason(storeId, variantId, reason, page);
        } else if (variantId != null) {
            result = movements.findByStoreIdAndVariantId(storeId, variantId, page);
        } else if (reason != null) {
            result = movements.findByStoreIdAndReason(storeId, reason, page);
        } else {
            result = movements.findByStoreId(storeId, page);
        }
        Map<UUID, String> names = queries.names(result.getContent().stream()
                .map(StockMovement::getVariantId).collect(Collectors.toSet()));
        return PageResponse.of(result, movement -> InventoryResponses.movement(movement,
                names.getOrDefault(movement.getVariantId(), movement.getVariantId().toString())));
    }

    @Transactional
    public MovementResponse create(MovementRequest request) {
        if (!request.reason().manual()) {
            throw new BusinessRuleException("Este motivo de movimentação não pode ser lançado manualmente.");
        }
        UUID storeId = StoreContext.requireStoreId();
        StockMovement movement = ledger.apply(new LedgerCommand(storeId, request.variantId(), request.reason(),
                request.quantity(), request.unitCost(), request.lotCode(), request.expiryDate(), request.lotId(),
                request.notes(), StockLedger.REF_MANUAL, null));
        MovementResponse response = InventoryResponses.movement(movement,
                queries.names(Set.of(movement.getVariantId()))
                        .getOrDefault(movement.getVariantId(), movement.getVariantId().toString()));
        events.publishEvent(AuditEvent.of(AuditActions.STOCK_MOVED).entity("STOCK_MOVEMENT", movement.getId())
                .change(null, response).build());
        return response;
    }
}
