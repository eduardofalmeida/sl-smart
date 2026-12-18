package com.slsmart.kitchen.service;

import com.slsmart.kitchen.domain.KitchenStation;
import com.slsmart.kitchen.dto.KitchenStationRequest;
import com.slsmart.kitchen.dto.KitchenStationResponse;
import com.slsmart.kitchen.repository.KitchenStationRepository;
import com.slsmart.shared.audit.AuditActions;
import com.slsmart.shared.audit.AuditEvent;
import com.slsmart.shared.domain.Versions;
import com.slsmart.shared.exception.ApiException;
import com.slsmart.shared.exception.BusinessRuleException;
import com.slsmart.shared.exception.ErrorCode;
import com.slsmart.shared.exception.ErrorDetail;
import com.slsmart.shared.tenant.CrossTenantGuard;
import com.slsmart.shared.tenant.StoreContext;
import com.slsmart.shared.tenant.TenantContext;
import com.slsmart.shared.validation.Normalizers;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Locale;
import java.util.UUID;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class KitchenStationService {

    static final String ENTITY = "KITCHEN_STATION";
    static final String RESOURCE = "Estação de cozinha";

    private static final List<Seed> DEFAULTS = List.of(
            new Seed("Cozinha", "KITCHEN", 15, 0),
            new Seed("Churrasqueira", "GRILL", 20, 1),
            new Seed("Pizzaria", "PIZZA", 18, 2),
            new Seed("Bar", "BAR", 8, 3),
            new Seed("Drinks", "DRINKS", 8, 4));

    private final KitchenStationRepository stations;
    private final CrossTenantGuard crossTenantGuard;
    private final ApplicationEventPublisher events;

    public KitchenStationService(KitchenStationRepository stations, CrossTenantGuard crossTenantGuard,
                                 ApplicationEventPublisher events) {
        this.stations = stations;
        this.crossTenantGuard = crossTenantGuard;
        this.events = events;
    }

    @Transactional
    public List<KitchenStationResponse> list() {
        UUID storeId = StoreContext.requireStoreId();
        seedIfEmpty(storeId);
        return stations.findByStoreIdOrderBySortOrderAscNameAsc(storeId).stream()
                .map(KitchenResponses::station)
                .toList();
    }

    @Transactional
    public KitchenStationResponse create(KitchenStationRequest request) {
        UUID storeId = StoreContext.requireStoreId();
        seedIfEmpty(storeId);
        String name = request.name().trim();
        String code = request.code().trim().toUpperCase(Locale.ROOT);
        ensureUnique(storeId, name, code, null);
        KitchenStation saved = stations.saveAndFlush(new KitchenStation(TenantContext.requireTenantId(), storeId, name,
                code, request.alertAfterMinutes(), request.sortOrder()));
        KitchenStationResponse response = KitchenResponses.station(saved);
        events.publishEvent(AuditEvent.of(AuditActions.KITCHEN_STATION_CREATED).entity(ENTITY, saved.getId())
                .change(null, response).build());
        return response;
    }

    @Transactional
    public KitchenStationResponse update(UUID id, KitchenStationRequest request) {
        KitchenStation station = load(id);
        Versions.ensure(station, request.version());
        String name = request.name().trim();
        String code = request.code().trim().toUpperCase(Locale.ROOT);
        if (!station.getCode().equalsIgnoreCase(code)) {
            throw new BusinessRuleException("O código da estação não pode ser alterado.");
        }
        ensureUnique(station.getStoreId(), name, code, station.getId());
        KitchenStationResponse before = KitchenResponses.station(station);
        station.update(name, request.alertAfterMinutes(), request.sortOrder());
        KitchenStationResponse after = KitchenResponses.station(stations.saveAndFlush(station));
        events.publishEvent(AuditEvent.of(AuditActions.KITCHEN_STATION_UPDATED).entity(ENTITY, id)
                .change(before, after).build());
        return after;
    }

    @Transactional
    public KitchenStationResponse activate(UUID id) {
        KitchenStation station = load(id);
        if (!station.isActive()) {
            station.activate();
            events.publishEvent(AuditEvent.of(AuditActions.KITCHEN_STATION_ACTIVATED).entity(ENTITY, id).build());
        }
        return KitchenResponses.station(stations.saveAndFlush(station));
    }

    @Transactional
    public KitchenStationResponse deactivate(UUID id) {
        KitchenStation station = load(id);
        if (station.isActive()) {
            station.deactivate();
            events.publishEvent(AuditEvent.of(AuditActions.KITCHEN_STATION_DEACTIVATED).entity(ENTITY, id).build());
        }
        return KitchenResponses.station(stations.saveAndFlush(station));
    }

    KitchenStation requireActive(UUID id) {
        KitchenStation station = load(id);
        if (!station.isActive()) {
            throw new BusinessRuleException("A estação \"" + station.getName() + "\" está desativada.");
        }
        return station;
    }

    KitchenStation defaultStation() {
        UUID storeId = StoreContext.requireStoreId();
        seedIfEmpty(storeId);
        return stations.findFirstByStoreIdAndActiveTrueOrderBySortOrderAscNameAsc(storeId)
                .orElseThrow(() -> new BusinessRuleException("Cadastre uma estação de cozinha ativa."));
    }

    /** Estações ativas da loja por código (D-122). */
    Map<String, KitchenStation> activeByCode() {
        UUID storeId = StoreContext.requireStoreId();
        seedIfEmpty(storeId);
        Map<String, KitchenStation> byCode = new HashMap<>();
        stations.findByStoreIdOrderBySortOrderAscNameAsc(storeId).stream().filter(KitchenStation::isActive)
                .forEach(station -> byCode.putIfAbsent(station.getCode(), station));
        return byCode;
    }

    KitchenStation load(UUID id) {
        return stations.findByIdAndStoreId(id, StoreContext.requireStoreId())
                .orElseThrow(() -> crossTenantGuard.notFound(ENTITY, id, RESOURCE));
    }

    private void seedIfEmpty(UUID storeId) {
        if (stations.countByStoreId(storeId) > 0) {
            return;
        }
        UUID tenantId = TenantContext.requireTenantId();
        for (Seed seed : DEFAULTS) {
            stations.save(new KitchenStation(tenantId, storeId, seed.name, seed.code, seed.alert, seed.sort));
        }
        stations.flush();
    }

    private void ensureUnique(UUID storeId, String name, String code, UUID ignoreId) {
        if (stations.nameInUse(storeId, name, ignoreId)) {
            throw new ApiException(ErrorCode.DUPLICATE_VALUE, "Já existe uma estação com este nome nesta loja.",
                    List.of(new ErrorDetail("name", "Nome já cadastrado.", "Unique")));
        }
        if (stations.codeInUse(storeId, code, ignoreId)) {
            throw new ApiException(ErrorCode.DUPLICATE_VALUE, "Já existe uma estação com este código nesta loja.",
                    List.of(new ErrorDetail("code", "Código já cadastrado.", "Unique")));
        }
        Normalizers.text(name);
    }

    private record Seed(String name, String code, int alert, int sort) {
    }
}
