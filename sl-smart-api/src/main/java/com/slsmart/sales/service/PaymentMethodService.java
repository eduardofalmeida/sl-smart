package com.slsmart.sales.service;

import com.slsmart.sales.domain.PaymentKind;
import com.slsmart.sales.domain.PaymentMethod;
import com.slsmart.sales.dto.PaymentMethodRequest;
import com.slsmart.sales.dto.PaymentMethodResponse;
import com.slsmart.sales.repository.PaymentMethodRepository;
import com.slsmart.shared.audit.AuditActions;
import com.slsmart.shared.audit.AuditEvent;
import com.slsmart.shared.domain.Versions;
import com.slsmart.shared.exception.ApiException;
import com.slsmart.shared.exception.BusinessRuleException;
import com.slsmart.shared.exception.ErrorCode;
import com.slsmart.shared.exception.ErrorDetail;
import com.slsmart.shared.tenant.CrossTenantGuard;
import com.slsmart.shared.tenant.TenantContext;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class PaymentMethodService {

    static final String ENTITY = "PAYMENT_METHOD";
    static final String RESOURCE = "Forma de pagamento";

    /** Catálogo inicial da empresa. Bandeira e vale usam o tipo que o PDV já conhece. */
    static final List<DefaultMethod> DEFAULTS = List.of(
            new DefaultMethod("Dinheiro", PaymentKind.CASH, true, false, 0),
            new DefaultMethod("PIX", PaymentKind.PIX, false, true, 1),
            new DefaultMethod("Débito", PaymentKind.DEBIT, false, false, 2),
            new DefaultMethod("Débito Visa", PaymentKind.DEBIT, false, false, 3),
            new DefaultMethod("Débito Mastercard", PaymentKind.DEBIT, false, false, 4),
            new DefaultMethod("Débito Elo", PaymentKind.DEBIT, false, false, 5),
            new DefaultMethod("Crédito", PaymentKind.CREDIT, false, false, 6),
            new DefaultMethod("Crédito Visa", PaymentKind.CREDIT, false, false, 7),
            new DefaultMethod("Crédito Mastercard", PaymentKind.CREDIT, false, false, 8),
            new DefaultMethod("Crédito Elo", PaymentKind.CREDIT, false, false, 9),
            new DefaultMethod("Crédito American Express", PaymentKind.CREDIT, false, false, 10),
            new DefaultMethod("Crédito Hipercard", PaymentKind.CREDIT, false, false, 11),
            new DefaultMethod("Vale-refeição", PaymentKind.MEAL_VOUCHER, false, false, 12),
            new DefaultMethod("Alelo", PaymentKind.MEAL_VOUCHER, false, false, 13),
            new DefaultMethod("VR", PaymentKind.MEAL_VOUCHER, false, false, 14),
            new DefaultMethod("Pluxee", PaymentKind.MEAL_VOUCHER, false, false, 15),
            new DefaultMethod("Ticket", PaymentKind.MEAL_VOUCHER, false, false, 16),
            new DefaultMethod("Ben", PaymentKind.MEAL_VOUCHER, false, false, 17),
            new DefaultMethod("Vale-alimentação", PaymentKind.MEAL_VOUCHER, false, false, 18),
            new DefaultMethod("Fiado", PaymentKind.STORE_CREDIT, false, false, 19));

    record DefaultMethod(String name, PaymentKind kind, boolean opensDrawer, boolean requiresConfirmation, int sortOrder) {
    }

    private final PaymentMethodRepository repository;
    private final CrossTenantGuard crossTenantGuard;
    private final ApplicationEventPublisher events;

    public PaymentMethodService(PaymentMethodRepository repository, CrossTenantGuard crossTenantGuard,
                                ApplicationEventPublisher events) {
        this.repository = repository;
        this.crossTenantGuard = crossTenantGuard;
        this.events = events;
    }

    public void assertOfflineAllowed(UUID id) {
        PaymentMethod method = load(id);
        if (!method.isActive() || method.isRequiresConfirmation()
                || method.getKind() == PaymentKind.PIX
                || method.getKind() == PaymentKind.CREDIT
                || method.getKind() == PaymentKind.DEBIT) {
            throw new BusinessRuleException(
                    "Venda offline aceita apenas dinheiro, vale ou crédito da loja — sem autorização externa.");
        }
    }

    @Transactional
    public List<PaymentMethodResponse> list() {
        return ensureDefaults(TenantContext.requireTenantId()).stream()
                .map(PaymentMethodService::toResponse).toList();
    }

    @Transactional
    public PaymentMethodResponse create(PaymentMethodRequest request) {
        UUID tenantId = TenantContext.requireTenantId();
        String name = request.name().trim();
        ensureNameAvailable(tenantId, name, null);
        PaymentMethod saved = repository.saveAndFlush(new PaymentMethod(tenantId, name, request.kind(),
                request.opensDrawer(), request.requiresConfirmation() || request.kind() == PaymentKind.PIX,
                request.sortOrder()));
        PaymentMethodResponse response = toResponse(saved);
        events.publishEvent(AuditEvent.of(AuditActions.PAYMENT_METHOD_CREATED).entity(ENTITY, saved.getId())
                .change(null, response).build());
        return response;
    }

    @Transactional
    public PaymentMethodResponse update(UUID id, PaymentMethodRequest request) {
        PaymentMethod method = load(id);
        Versions.ensure(method, request.version());
        String name = request.name().trim();
        ensureNameAvailable(method.getTenantId(), name, method.getId());
        PaymentMethodResponse before = toResponse(method);
        method.update(name, request.kind(), request.opensDrawer(),
                request.requiresConfirmation() || request.kind() == PaymentKind.PIX, request.sortOrder());
        PaymentMethodResponse after = toResponse(repository.saveAndFlush(method));
        events.publishEvent(AuditEvent.of(AuditActions.PAYMENT_METHOD_UPDATED).entity(ENTITY, id)
                .change(before, after).build());
        return after;
    }

    @Transactional
    public PaymentMethodResponse activate(UUID id) {
        PaymentMethod method = load(id);
        if (!method.isActive()) {
            method.activate();
            events.publishEvent(AuditEvent.of(AuditActions.PAYMENT_METHOD_ACTIVATED).entity(ENTITY, id).build());
        }
        return toResponse(repository.saveAndFlush(method));
    }

    @Transactional
    public PaymentMethodResponse deactivate(UUID id) {
        PaymentMethod method = load(id);
        if (method.isActive()) {
            method.deactivate();
            events.publishEvent(AuditEvent.of(AuditActions.PAYMENT_METHOD_DEACTIVATED).entity(ENTITY, id).build());
        }
        return toResponse(repository.saveAndFlush(method));
    }

    public PaymentMethod requireActive(UUID id) {
        PaymentMethod method = load(id);
        if (!method.isActive()) {
            throw new BusinessRuleException("A forma de pagamento está desativada.");
        }
        return method;
    }

    @Transactional
    public PaymentMethod requireActiveOfKind(PaymentKind kind) {
        return ensureDefaults(TenantContext.requireTenantId()).stream()
                .filter(method -> method.isActive() && method.getKind() == kind)
                .findFirst()
                .orElseThrow(() -> new BusinessRuleException(
                        "Não há forma de pagamento \"" + kind + "\" ativa nesta empresa."));
    }

    private PaymentMethod load(UUID id) {
        return repository.findByIdAndTenantId(id, TenantContext.requireTenantId())
                .orElseThrow(() -> crossTenantGuard.notFound(ENTITY, id, RESOURCE));
    }

    /**
     * Inclui o que falta do catálogo padrão. Nome já cadastrado (mesmo desativado ou reordenado
     * depois) não é recriado. A ordem canônica só é aplicada enquanto ainda falta alguma forma.
     */
    private List<PaymentMethod> ensureDefaults(UUID tenantId) {
        List<PaymentMethod> current = repository.findByTenantIdOrderBySortOrderAscNameAsc(tenantId);
        Map<String, PaymentMethod> byName = new HashMap<>();
        for (PaymentMethod method : current) {
            byName.putIfAbsent(method.getName().toLowerCase(Locale.ROOT), method);
        }
        boolean missing = DEFAULTS.stream()
                .anyMatch(def -> !byName.containsKey(def.name().toLowerCase(Locale.ROOT)));
        if (!missing) {
            return current;
        }
        for (DefaultMethod def : DEFAULTS) {
            PaymentMethod existing = byName.get(def.name().toLowerCase(Locale.ROOT));
            if (existing == null) {
                repository.save(new PaymentMethod(tenantId, def.name(), def.kind(), def.opensDrawer(),
                        def.requiresConfirmation(), def.sortOrder()));
            } else if (existing.getSortOrder() != def.sortOrder()) {
                existing.moveTo(def.sortOrder());
            }
        }
        repository.flush();
        return repository.findByTenantIdOrderBySortOrderAscNameAsc(tenantId);
    }

    private void ensureNameAvailable(UUID tenantId, String name, UUID ignoreId) {
        if (repository.nameInUse(tenantId, name, ignoreId)) {
            throw new ApiException(ErrorCode.DUPLICATE_VALUE, "Já existe uma forma de pagamento com este nome.",
                    List.of(new ErrorDetail("name", "Nome já cadastrado.", "Unique")));
        }
    }

    static PaymentMethodResponse toResponse(PaymentMethod method) {
        return new PaymentMethodResponse(method.getId(), method.getName(), method.getKind(), method.isOpensDrawer(),
                method.isRequiresConfirmation(), method.isActive(), method.getSortOrder(), method.getCreatedAt(),
                method.getUpdatedAt(), method.getVersion());
    }
}
