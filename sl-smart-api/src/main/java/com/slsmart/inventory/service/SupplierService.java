package com.slsmart.inventory.service;

import com.slsmart.inventory.domain.Supplier;
import com.slsmart.inventory.dto.SupplierRequest;
import com.slsmart.inventory.dto.SupplierResponse;
import com.slsmart.inventory.repository.SupplierRepository;
import com.slsmart.shared.audit.AuditActions;
import com.slsmart.shared.audit.AuditEvent;
import com.slsmart.shared.domain.Versions;
import com.slsmart.shared.dto.AddressMapper;
import com.slsmart.shared.exception.ApiException;
import com.slsmart.shared.exception.ErrorCode;
import com.slsmart.shared.exception.ErrorDetail;
import com.slsmart.shared.tenant.CrossTenantGuard;
import com.slsmart.shared.tenant.TenantContext;
import com.slsmart.shared.validation.CnpjValidator;
import com.slsmart.shared.validation.Normalizers;
import com.slsmart.shared.web.PageResponse;
import com.slsmart.shared.web.Pageables;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.stream.Collectors;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class SupplierService {

    static final String ENTITY = "SUPPLIER";
    static final String RESOURCE = "Fornecedor";
    private static final Map<String, String> SORTS = Map.of("name", "name", "createdAt", "createdAt");

    private final SupplierRepository repository;
    private final AddressMapper addresses;
    private final CrossTenantGuard crossTenantGuard;
    private final ApplicationEventPublisher events;

    public SupplierService(SupplierRepository repository, AddressMapper addresses, CrossTenantGuard crossTenantGuard,
                           ApplicationEventPublisher events) {
        this.repository = repository;
        this.addresses = addresses;
        this.crossTenantGuard = crossTenantGuard;
        this.events = events;
    }

    @Transactional(readOnly = true)
    public PageResponse<SupplierResponse> list(String search, Boolean active, Pageable pageable) {
        UUID tenantId = TenantContext.requireTenantId();
        Pageable page = Pageables.sanitize(pageable, SORTS, Sort.by("name"));
        String pattern = like(search);
        String digits = search == null ? null : search.replaceAll("[^0-9A-Za-z]", "").toUpperCase();
        return PageResponse.of(repository.search(tenantId, pattern, digits == null || digits.isBlank() ? null : digits,
                active, page), this::toResponse);
    }

    @Transactional(readOnly = true)
    public SupplierResponse get(UUID id) {
        return toResponse(load(id));
    }

    @Transactional
    public SupplierResponse create(SupplierRequest request) {
        UUID tenantId = TenantContext.requireTenantId();
        String name = request.name().trim();
        String document = CnpjValidator.normalize(Normalizers.text(request.document()));
        ensureNameAvailable(tenantId, name, null);
        ensureDocumentAvailable(tenantId, document, null);
        Supplier supplier = repository.saveAndFlush(new Supplier(tenantId, name, Normalizers.text(request.tradeName()),
                document, Normalizers.email(request.email()), Normalizers.phone(request.phone()),
                Normalizers.text(request.notes()), addresses.toEntity(request.address())));
        SupplierResponse response = toResponse(supplier);
        events.publishEvent(AuditEvent.of(AuditActions.SUPPLIER_CREATED).entity(ENTITY, supplier.getId())
                .change(null, response).build());
        return response;
    }

    @Transactional
    public SupplierResponse update(UUID id, SupplierRequest request) {
        Supplier supplier = load(id);
        Versions.ensure(supplier, request.version());
        String name = request.name().trim();
        String document = CnpjValidator.normalize(Normalizers.text(request.document()));
        ensureNameAvailable(supplier.getTenantId(), name, id);
        ensureDocumentAvailable(supplier.getTenantId(), document, id);
        SupplierResponse before = toResponse(supplier);
        supplier.update(name, Normalizers.text(request.tradeName()), document, Normalizers.email(request.email()),
                Normalizers.phone(request.phone()), Normalizers.text(request.notes()),
                addresses.toEntity(request.address()));
        SupplierResponse after = toResponse(repository.saveAndFlush(supplier));
        events.publishEvent(AuditEvent.of(AuditActions.SUPPLIER_UPDATED).entity(ENTITY, id).change(before, after).build());
        return after;
    }

    @Transactional
    public SupplierResponse activate(UUID id) {
        Supplier supplier = load(id);
        if (!supplier.isActive()) {
            supplier.activate();
            events.publishEvent(AuditEvent.of(AuditActions.SUPPLIER_ACTIVATED).entity(ENTITY, id).build());
        }
        return toResponse(repository.saveAndFlush(supplier));
    }

    @Transactional
    public SupplierResponse deactivate(UUID id) {
        Supplier supplier = load(id);
        if (supplier.isActive()) {
            supplier.deactivate();
            events.publishEvent(AuditEvent.of(AuditActions.SUPPLIER_DEACTIVATED).entity(ENTITY, id).build());
        }
        return toResponse(repository.saveAndFlush(supplier));
    }

    @Transactional(readOnly = true)
    public Map<UUID, String> names(Collection<UUID> ids) {
        if (ids == null || ids.isEmpty()) {
            return Map.of();
        }
        List<UUID> present = ids.stream().filter(Objects::nonNull).distinct().toList();
        if (present.isEmpty()) {
            return Map.of();
        }
        UUID tenantId = TenantContext.requireTenantId();
        return repository.findAllById(present).stream()
                .filter(supplier -> tenantId.equals(supplier.getTenantId()))
                .collect(Collectors.toMap(Supplier::getId, Supplier::getName, (left, right) -> left));
    }

    @Transactional(readOnly = true)
    public List<SupplierName> activeNames() {
        return repository.search(TenantContext.requireTenantId(), null, null, true,
                        PageRequest.of(0, 200, Sort.by("name")))
                .map(supplier -> new SupplierName(supplier.getId(), supplier.getName()))
                .getContent();
    }

    public record SupplierName(UUID id, String name) {
    }

    public Supplier requireActive(UUID id) {
        Supplier supplier = load(id);
        if (!supplier.isActive()) {
            throw new com.slsmart.shared.exception.BusinessRuleException("O fornecedor está inativo.");
        }
        return supplier;
    }

    private void ensureNameAvailable(UUID tenantId, String name, UUID currentId) {
        boolean taken = currentId == null
                ? repository.existsByTenantIdAndNameIgnoreCase(tenantId, name)
                : repository.existsByTenantIdAndNameIgnoreCaseAndIdNot(tenantId, name, currentId);
        if (taken) {
            throw new ApiException(ErrorCode.DUPLICATE_VALUE, "Já existe um fornecedor com este nome.",
                    List.of(new ErrorDetail("name", "Já existe um fornecedor com este nome.", "Duplicate")));
        }
    }

    private void ensureDocumentAvailable(UUID tenantId, String document, UUID currentId) {
        if (document == null) {
            return;
        }
        boolean taken = currentId == null
                ? repository.existsByTenantIdAndDocument(tenantId, document)
                : repository.existsByTenantIdAndDocumentAndIdNot(tenantId, document, currentId);
        if (taken) {
            throw new ApiException(ErrorCode.DUPLICATE_VALUE, "Já existe um fornecedor com este CNPJ.",
                    List.of(new ErrorDetail("document", "Já existe um fornecedor com este CNPJ.", "Duplicate")));
        }
    }

    private SupplierResponse toResponse(Supplier supplier) {
        return InventoryResponses.supplier(supplier, addresses);
    }

    Supplier load(UUID id) {
        return repository.findByIdAndTenantId(id, TenantContext.requireTenantId())
                .orElseThrow(() -> crossTenantGuard.notFound(ENTITY, id, RESOURCE));
    }

    private static String like(String search) {
        if (search == null || search.isBlank()) {
            return null;
        }
        return "%" + search.trim().toLowerCase() + "%";
    }
}
