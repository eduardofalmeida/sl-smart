package com.slsmart.catalog.service;

import com.slsmart.catalog.domain.Category;
import com.slsmart.catalog.domain.Product;
import com.slsmart.catalog.repository.CategoryRepository;
import com.slsmart.catalog.repository.ProductRepository;
import com.slsmart.shared.tenant.TenantContext;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Isenção da taxa de serviço (D-124): o produto é isento quando ele, a categoria ou a categoria pai estão marcados.
 * A comanda copia o resultado no lançamento do item, como faz com o preço.
 */
@Service
public class ServiceFeeEligibilityQuery {

    private final ProductRepository products;
    private final CategoryRepository categories;

    public ServiceFeeEligibilityQuery(ProductRepository products, CategoryRepository categories) {
        this.products = products;
        this.categories = categories;
    }

    @Transactional(readOnly = true)
    public boolean exempt(UUID productId) {
        if (productId == null) {
            return false;
        }
        UUID tenantId = TenantContext.requireTenantId();
        Product product = products.findByIdAndTenantId(productId, tenantId).orElse(null);
        if (product == null) {
            return false;
        }
        if (product.isServiceFeeExempt()) {
            return true;
        }
        Category category = product.getCategoryId() == null ? null
                : categories.findByIdAndTenantId(product.getCategoryId(), tenantId).orElse(null);
        if (category == null) {
            return false;
        }
        if (category.isServiceFeeExempt()) {
            return true;
        }
        return category.getParentId() != null && categories.findByIdAndTenantId(category.getParentId(), tenantId)
                .map(Category::isServiceFeeExempt).orElse(false);
    }
}
