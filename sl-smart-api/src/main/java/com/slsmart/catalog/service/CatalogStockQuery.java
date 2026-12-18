package com.slsmart.catalog.service;

import com.slsmart.catalog.dto.PurchasePackaging;
import com.slsmart.catalog.dto.StockableVariant;
import com.slsmart.catalog.repository.ProductSpecifications;
import com.slsmart.catalog.repository.ProductVariantRepository;
import com.slsmart.shared.exception.BusinessRuleException;
import com.slsmart.shared.tenant.CrossTenantGuard;
import com.slsmart.shared.tenant.TenantContext;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Consultas de catálogo usadas pelo estoque, sem expor o repositório do módulo. */
@Service
public class CatalogStockQuery {

    static final String VARIANT_ENTITY = "VARIANT";
    static final String VARIANT_RESOURCE = "Variação";

    private final ProductVariantRepository variants;
    private final CrossTenantGuard crossTenantGuard;

    public CatalogStockQuery(ProductVariantRepository variants, CrossTenantGuard crossTenantGuard) {
        this.variants = variants;
        this.crossTenantGuard = crossTenantGuard;
    }

    @Transactional(readOnly = true)
    public StockableVariant requireTracked(UUID variantId) {
        StockableVariant variant = variants.findStockable(TenantContext.requireTenantId(), variantId)
                .orElseThrow(() -> crossTenantGuard.notFound(VARIANT_ENTITY, variantId, VARIANT_RESOURCE));
        if (!variant.trackStock()) {
            throw new BusinessRuleException(
                    "O produto \"" + variant.displayName() + "\" não controla estoque. Ative o controle no cadastro.");
        }
        return variant;
    }

    /** Embalagem de compra cadastrada na variação, se houver (D-126). */
    @Transactional(readOnly = true)
    public Optional<PurchasePackaging> packaging(UUID variantId) {
        return variants.findWithProduct(variantId)
                .filter(variant -> variant.getPurchaseUnit() != null && variant.getPurchaseFactor() != null)
                .map(variant -> new PurchasePackaging(variant.getPurchaseUnit(), variant.getPurchaseFactor(),
                        variant.getProduct().getUnit()));
    }

    @Transactional(readOnly = true)
    public List<StockableVariant> findByIds(Collection<UUID> ids) {
        if (ids.isEmpty()) {
            return List.of();
        }
        return variants.findStockableByIds(TenantContext.requireTenantId(), ids);
    }

    @Transactional(readOnly = true)
    public Page<StockableVariant> searchTracked(String search, Pageable pageable) {
        return variants.searchTracked(TenantContext.requireTenantId(), ProductSpecifications.likePattern(search),
                pageable);
    }
}
