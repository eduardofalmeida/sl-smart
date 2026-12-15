package com.slsmart.cash.service;

import com.slsmart.cash.domain.CashRegister;
import com.slsmart.cash.dto.CashRegisterRequest;
import com.slsmart.cash.dto.CashRegisterResponse;
import com.slsmart.cash.repository.CashRegisterRepository;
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
import java.util.List;
import java.util.UUID;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class CashRegisterService {

    static final String ENTITY = "CASH_REGISTER";
    static final String RESOURCE = "Terminal de caixa";

    private final CashRegisterRepository repository;
    private final CrossTenantGuard crossTenantGuard;
    private final ApplicationEventPublisher events;

    public CashRegisterService(CashRegisterRepository repository, CrossTenantGuard crossTenantGuard,
                               ApplicationEventPublisher events) {
        this.repository = repository;
        this.crossTenantGuard = crossTenantGuard;
        this.events = events;
    }

    @Transactional(readOnly = true)
    public List<CashRegisterResponse> list() {
        return repository.findByStoreIdOrderByNameAsc(StoreContext.requireStoreId()).stream()
                .map(CashResponses::register).toList();
    }

    @Transactional
    public CashRegisterResponse create(CashRegisterRequest request) {
        UUID storeId = StoreContext.requireStoreId();
        String name = request.name().trim();
        ensureNameAvailable(storeId, name, null);
        CashRegister saved = repository.saveAndFlush(new CashRegister(TenantContext.requireTenantId(), storeId, name));
        CashRegisterResponse response = CashResponses.register(saved);
        events.publishEvent(AuditEvent.of(AuditActions.CASH_REGISTER_CREATED).entity(ENTITY, saved.getId())
                .change(null, response).build());
        return response;
    }

    @Transactional
    public CashRegisterResponse update(UUID id, CashRegisterRequest request) {
        CashRegister register = load(id);
        Versions.ensure(register, request.version());
        String name = request.name().trim();
        ensureNameAvailable(register.getStoreId(), name, register.getId());
        CashRegisterResponse before = CashResponses.register(register);
        register.rename(name);
        CashRegisterResponse after = CashResponses.register(repository.saveAndFlush(register));
        events.publishEvent(AuditEvent.of(AuditActions.CASH_REGISTER_UPDATED).entity(ENTITY, id)
                .change(before, after).build());
        return after;
    }

    @Transactional
    public CashRegisterResponse activate(UUID id) {
        CashRegister register = load(id);
        if (!register.isActive()) {
            register.activate();
            events.publishEvent(AuditEvent.of(AuditActions.CASH_REGISTER_ACTIVATED).entity(ENTITY, id).build());
        }
        return CashResponses.register(repository.saveAndFlush(register));
    }

    @Transactional
    public CashRegisterResponse deactivate(UUID id) {
        CashRegister register = load(id);
        if (register.isActive()) {
            register.deactivate();
            events.publishEvent(AuditEvent.of(AuditActions.CASH_REGISTER_DEACTIVATED).entity(ENTITY, id).build());
        }
        return CashResponses.register(repository.saveAndFlush(register));
    }

    CashRegister load(UUID id) {
        return repository.findByIdAndStoreId(id, StoreContext.requireStoreId())
                .orElseThrow(() -> crossTenantGuard.notFound(ENTITY, id, RESOURCE));
    }

    private void ensureNameAvailable(UUID storeId, String name, UUID ignoreId) {
        if (repository.nameInUse(storeId, name, ignoreId)) {
            throw new ApiException(ErrorCode.DUPLICATE_VALUE, "Já existe um terminal com este nome nesta loja.",
                    List.of(new ErrorDetail("name", "Nome já cadastrado.", "Unique")));
        }
        Normalizers.text(name);
    }
}
