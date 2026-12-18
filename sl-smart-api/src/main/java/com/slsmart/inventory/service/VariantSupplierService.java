package com.slsmart.inventory.service;

import com.slsmart.catalog.service.CatalogStockQuery;
import com.slsmart.inventory.domain.VariantSupplier;
import com.slsmart.inventory.dto.VariantSupplierRequest;
import com.slsmart.inventory.dto.VariantSupplierResponse;
import com.slsmart.inventory.repository.VariantSupplierRepository;
import com.slsmart.shared.audit.AuditActions;
import com.slsmart.shared.audit.AuditEvent;
import com.slsmart.shared.exception.ApiException;
import com.slsmart.shared.exception.ErrorCode;
import com.slsmart.shared.exception.ErrorDetail;
import com.slsmart.shared.tenant.TenantContext;
import com.slsmart.shared.validation.Normalizers;
import java.math.BigDecimal;
import java.time.Clock;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Fornecedores de cada variação (D-127): cadastro manual na tela do estoque e aprendizado pelo recebimento
 * (o primeiro fornecedor que entrega vira o preferido). O preferido define onde a reposição gera o rascunho.
 */
@Service
public class VariantSupplierService {

    static final String ENTITY = "VARIANT_SUPPLIERS";

    private final VariantSupplierRepository repository;
    private final SupplierService suppliers;
    private final CatalogStockQuery catalog;
    private final ApplicationEventPublisher events;
    private final Clock clock;

    public VariantSupplierService(VariantSupplierRepository repository, SupplierService suppliers,
                                  CatalogStockQuery catalog, ApplicationEventPublisher events, Clock clock) {
        this.repository = repository;
        this.suppliers = suppliers;
        this.catalog = catalog;
        this.events = events;
        this.clock = clock;
    }

    @Transactional(readOnly = true)
    public List<VariantSupplierResponse> list(UUID variantId) {
        catalog.requireTracked(variantId);
        return toResponses(repository.findByVariantIdOrderByPreferredDescCreatedAtAsc(variantId));
    }

    @Transactional
    public List<VariantSupplierResponse> replace(UUID variantId, VariantSupplierRequest request) {
        catalog.requireTracked(variantId);
        validate(request);
        List<VariantSupplier> current = repository.findByVariantIdOrderByPreferredDescCreatedAtAsc(variantId);
        List<VariantSupplierResponse> before = toResponses(current);
        Map<UUID, VariantSupplier> bySupplier = current.stream()
                .collect(Collectors.toMap(VariantSupplier::getSupplierId, Function.identity()));
        Set<UUID> kept = request.suppliers().stream().map(VariantSupplierRequest.Link::supplierId)
                .collect(Collectors.toSet());
        // Tira a marca de preferido antes de gravar a nova, por causa do índice único parcial.
        current.forEach(link -> link.markPreferred(false));
        current.stream().filter(link -> !kept.contains(link.getSupplierId())).forEach(repository::delete);
        repository.flush();
        boolean anyPreferred = request.suppliers().stream().anyMatch(link -> Boolean.TRUE.equals(link.preferred()));
        List<VariantSupplier> saved = new ArrayList<>();
        for (int i = 0; i < request.suppliers().size(); i++) {
            VariantSupplierRequest.Link link = request.suppliers().get(i);
            VariantSupplier entity = bySupplier.get(link.supplierId());
            if (entity == null) {
                suppliers.requireActive(link.supplierId());
                entity = new VariantSupplier(TenantContext.requireTenantId(), variantId, link.supplierId());
            }
            entity.update(Normalizers.text(link.supplierCode()), link.purchaseUnit(), link.purchaseFactor(),
                    link.leadTimeDays());
            // Um fornecedor só já é o preferido; com vários, vale o marcado.
            entity.markPreferred(anyPreferred ? Boolean.TRUE.equals(link.preferred()) : i == 0);
            saved.add(repository.save(entity));
        }
        repository.flush();
        List<VariantSupplierResponse> after = toResponses(saved);
        events.publishEvent(AuditEvent.of(AuditActions.VARIANT_SUPPLIERS_UPDATED).entity(ENTITY, variantId)
                .change(before, after).build());
        return after.stream().sorted((a, b) -> Boolean.compare(b.preferred(), a.preferred())).toList();
    }

    /** Fornecedor preferido de cada variação (só as que têm). */
    @Transactional(readOnly = true)
    public Map<UUID, VariantSupplier> preferred(Collection<UUID> variantIds) {
        if (variantIds.isEmpty()) {
            return Map.of();
        }
        return repository.findByVariantIdInAndPreferredTrue(variantIds).stream()
                .collect(Collectors.toMap(VariantSupplier::getVariantId, Function.identity()));
    }

    @Transactional(readOnly = true)
    public Optional<VariantSupplier> link(UUID variantId, UUID supplierId) {
        return repository.findByVariantIdAndSupplierId(variantId, supplierId);
    }

    /**
     * Recebimento de pedido (na transação de quem chama): atualiza o último custo da unidade de estoque e cria o
     * vínculo se ainda não existir — preferido quando a variação ainda não tem um.
     */
    public void recordReceipt(UUID supplierId, UUID variantId, BigDecimal stockUnitCost) {
        VariantSupplier link = repository.findByVariantIdAndSupplierId(variantId, supplierId).orElseGet(() -> {
            VariantSupplier created = new VariantSupplier(TenantContext.requireTenantId(), variantId, supplierId);
            created.markPreferred(!repository.existsByVariantIdAndPreferredTrue(variantId));
            return created;
        });
        link.recordReceipt(stockUnitCost, clock.instant());
        repository.save(link);
    }

    private static void validate(VariantSupplierRequest request) {
        List<ErrorDetail> errors = new ArrayList<>();
        Set<UUID> seen = new HashSet<>();
        long preferred = 0;
        for (int i = 0; i < request.suppliers().size(); i++) {
            VariantSupplierRequest.Link link = request.suppliers().get(i);
            String path = "suppliers[" + i + "]";
            if (!seen.add(link.supplierId())) {
                errors.add(new ErrorDetail(path + ".supplierId", "Fornecedor repetido.", "Unique"));
            }
            if ((link.purchaseUnit() == null) != (link.purchaseFactor() == null)) {
                errors.add(new ErrorDetail(path + ".purchaseFactor",
                        "Informe a embalagem e quantas unidades vêm nela.", "Packaging"));
            }
            if (Boolean.TRUE.equals(link.preferred())) {
                preferred++;
            }
        }
        if (preferred > 1) {
            errors.add(new ErrorDetail("suppliers", "Marque só um fornecedor preferido.", "Preferred"));
        }
        if (!errors.isEmpty()) {
            throw new ApiException(ErrorCode.VALIDATION_ERROR, "Um ou mais campos estão inválidos.", errors);
        }
    }

    private List<VariantSupplierResponse> toResponses(List<VariantSupplier> links) {
        Map<UUID, String> names = links.isEmpty() ? new HashMap<>()
                : suppliers.names(links.stream().map(VariantSupplier::getSupplierId).toList());
        return links.stream().map(link -> new VariantSupplierResponse(link.getId(), link.getVariantId(),
                link.getSupplierId(), names.get(link.getSupplierId()), link.isPreferred(), link.getSupplierCode(),
                link.getLastCost(), link.getLastReceivedAt(), link.getPurchaseUnit(), link.getPurchaseFactor(),
                link.getLeadTimeDays())).toList();
    }
}
