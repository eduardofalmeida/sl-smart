package com.slsmart.dining.service;

import com.slsmart.dining.domain.DiningTable;
import com.slsmart.dining.domain.Tab;
import com.slsmart.dining.domain.TabStatus;
import com.slsmart.dining.dto.DiningTableRequest;
import com.slsmart.dining.dto.DiningTableResponse;
import com.slsmart.dining.dto.TableLayoutRequest;
import com.slsmart.dining.repository.DiningTableRepository;
import com.slsmart.dining.repository.TabRepository;
import com.slsmart.realtime.StoreRealtimeEvent;
import com.slsmart.shared.audit.AuditActions;
import com.slsmart.shared.audit.AuditEvent;
import com.slsmart.shared.domain.Versions;
import com.slsmart.shared.exception.ApiException;
import com.slsmart.shared.exception.ErrorCode;
import com.slsmart.shared.exception.ErrorDetail;
import com.slsmart.shared.tenant.CrossTenantGuard;
import com.slsmart.shared.tenant.StoreContext;
import com.slsmart.shared.tenant.TenantContext;
import com.slsmart.shared.validation.Normalizers;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class DiningTableService {

    static final String ENTITY = "DINING_TABLE";
    static final String RESOURCE = "Mesa";
    private static final List<TabStatus> OPEN_TAB = List.of(TabStatus.OPEN, TabStatus.AWAITING_PAYMENT);

    private final DiningTableRepository tables;
    private final TabRepository tabs;
    private final CrossTenantGuard crossTenantGuard;
    private final ApplicationEventPublisher events;

    public DiningTableService(DiningTableRepository tables, TabRepository tabs, CrossTenantGuard crossTenantGuard,
                              ApplicationEventPublisher events) {
        this.tables = tables;
        this.tabs = tabs;
        this.crossTenantGuard = crossTenantGuard;
        this.events = events;
    }

    @Transactional(readOnly = true)
    public List<DiningTableResponse> list() {
        UUID storeId = StoreContext.requireStoreId();
        Map<UUID, List<Tab>> open = tabs.findByStoreIdAndStatusIn(storeId, OPEN_TAB).stream()
                .filter(tab -> tab.getDiningTableId() != null)
                .sorted(Comparator.comparing(Tab::getCreatedAt, Comparator.nullsLast(Comparator.naturalOrder())))
                .collect(Collectors.groupingBy(Tab::getDiningTableId));
        return tables.findByStoreIdOrderByNameAsc(storeId).stream()
                .map(table -> DiningResponses.table(table, open.get(table.getId())))
                .toList();
    }

    @Transactional
    public DiningTableResponse create(DiningTableRequest request) {
        UUID storeId = StoreContext.requireStoreId();
        String name = request.name().trim();
        ensureNameAvailable(storeId, name, null);
        int y = request.posY() != null ? request.posY() : tables.maxPosY(storeId) + 80;
        int x = request.posX() != null ? request.posX() : 40;
        DiningTable saved = tables.saveAndFlush(new DiningTable(TenantContext.requireTenantId(), storeId, name,
                request.seats(), x, y));
        DiningTableResponse response = DiningResponses.table(saved, null);
        events.publishEvent(AuditEvent.of(AuditActions.DINING_TABLE_CREATED).entity(ENTITY, saved.getId())
                .change(null, response).build());
        publishFloor(storeId);
        return response;
    }

    @Transactional
    public DiningTableResponse update(UUID id, DiningTableRequest request) {
        DiningTable table = load(id);
        Versions.ensure(table, request.version());
        String name = request.name().trim();
        ensureNameAvailable(table.getStoreId(), name, table.getId());
        DiningTableResponse before = DiningResponses.table(table, null);
        table.update(name, request.seats());
        if (request.posX() != null && request.posY() != null) {
            table.move(request.posX(), request.posY());
        }
        DiningTableResponse after = DiningResponses.table(tables.saveAndFlush(table), openTabs(table.getId()));
        events.publishEvent(AuditEvent.of(AuditActions.DINING_TABLE_UPDATED).entity(ENTITY, id)
                .change(before, after).build());
        publishFloor(table.getStoreId());
        return after;
    }

    @Transactional
    public List<DiningTableResponse> layout(TableLayoutRequest request) {
        for (TableLayoutRequest.Position position : request.tables()) {
            DiningTable table = load(position.id());
            Versions.ensure(table, position.version());
            table.move(position.posX(), position.posY());
            tables.save(table);
        }
        publishFloor(StoreContext.requireStoreId());
        return list();
    }

    @Transactional
    public DiningTableResponse activate(UUID id) {
        DiningTable table = load(id);
        if (!table.isActive()) {
            table.activate();
            events.publishEvent(AuditEvent.of(AuditActions.DINING_TABLE_ACTIVATED).entity(ENTITY, id).build());
        }
        publishFloor(table.getStoreId());
        return DiningResponses.table(tables.saveAndFlush(table), openTabs(id));
    }

    @Transactional
    public DiningTableResponse deactivate(UUID id) {
        DiningTable table = load(id);
        if (table.isActive()) {
            table.deactivate();
            events.publishEvent(AuditEvent.of(AuditActions.DINING_TABLE_DEACTIVATED).entity(ENTITY, id).build());
        }
        publishFloor(table.getStoreId());
        return DiningResponses.table(tables.saveAndFlush(table), null);
    }

    @Transactional
    public DiningTableResponse reserve(UUID id) {
        DiningTable table = lock(id);
        table.reserve();
        publishFloor(table.getStoreId());
        return DiningResponses.table(tables.saveAndFlush(table), null);
    }

    @Transactional
    public DiningTableResponse unreserve(UUID id) {
        DiningTable table = lock(id);
        table.unreserve();
        publishFloor(table.getStoreId());
        return DiningResponses.table(tables.saveAndFlush(table), null);
    }

    DiningTable lock(UUID id) {
        return tables.lockById(id)
                .filter(item -> item.getStoreId().equals(StoreContext.requireStoreId()))
                .orElseThrow(() -> crossTenantGuard.notFound(ENTITY, id, RESOURCE));
    }

    DiningTable load(UUID id) {
        return tables.findByIdAndStoreId(id, StoreContext.requireStoreId())
                .orElseThrow(() -> crossTenantGuard.notFound(ENTITY, id, RESOURCE));
    }

    List<Tab> openTabs(UUID tableId) {
        return tabs.findByDiningTableIdAndStatusInOrderByCreatedAtAsc(tableId, OPEN_TAB);
    }

    /** Recalcula o estado da mesa a partir das comandas abertas nela (D-125). */
    DiningTable sync(UUID tableId) {
        DiningTable table = lock(tableId);
        table.syncWithTabs(tabs.countByDiningTableIdAndStatus(tableId, TabStatus.OPEN),
                tabs.countByDiningTableIdAndStatus(tableId, TabStatus.AWAITING_PAYMENT));
        return tables.save(table);
    }

    private void publishFloor(UUID storeId) {
        events.publishEvent(StoreRealtimeEvent.floor(storeId, Map.of("type", "TABLES")));
    }

    private void ensureNameAvailable(UUID storeId, String name, UUID ignoreId) {
        if (tables.nameInUse(storeId, name, ignoreId)) {
            throw new ApiException(ErrorCode.DUPLICATE_VALUE, "Já existe uma mesa com este nome nesta loja.",
                    List.of(new ErrorDetail("name", "Nome já cadastrado.", "Unique")));
        }
        Normalizers.text(name);
    }
}
