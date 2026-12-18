package com.slsmart.catalog.service;

import com.slsmart.catalog.domain.Category;
import com.slsmart.catalog.domain.Product;
import com.slsmart.catalog.repository.CategoryRepository;
import com.slsmart.catalog.repository.ProductRepository;
import com.slsmart.shared.tenant.TenantContext;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Preferência de estação do KDS por produto (D-122): código do produto, da categoria e da categoria pai,
 * nessa ordem. A loja resolve o primeiro código que tiver estação ativa; sem nenhum, usa a padrão.
 */
@Service
public class KitchenRoutingQuery {

    private final ProductRepository products;
    private final CategoryRepository categories;

    public KitchenRoutingQuery(ProductRepository products, CategoryRepository categories) {
        this.products = products;
        this.categories = categories;
    }

    @Transactional(readOnly = true)
    public Map<UUID, List<String>> stationPreferences(Collection<UUID> productIds) {
        Set<UUID> ids = productIds.stream().filter(java.util.Objects::nonNull).collect(Collectors.toSet());
        if (ids.isEmpty()) {
            return Map.of();
        }
        UUID tenantId = TenantContext.requireTenantId();
        List<Product> found = products.findAllByTenantIdAndIdIn(tenantId, ids);
        Map<UUID, Category> byId = load(tenantId, found.stream().map(Product::getCategoryId).collect(Collectors.toSet()));
        Set<UUID> parents = new HashSet<>();
        byId.values().forEach(category -> {
            if (category.getParentId() != null && !byId.containsKey(category.getParentId())) {
                parents.add(category.getParentId());
            }
        });
        byId.putAll(load(tenantId, parents));
        Map<UUID, List<String>> result = new HashMap<>();
        for (Product product : found) {
            List<String> codes = new ArrayList<>(3);
            add(codes, product.getKitchenStationCode());
            Category category = byId.get(product.getCategoryId());
            if (category != null) {
                add(codes, category.getKitchenStationCode());
                Category parent = category.getParentId() == null ? null : byId.get(category.getParentId());
                if (parent != null) {
                    add(codes, parent.getKitchenStationCode());
                }
            }
            result.put(product.getId(), List.copyOf(codes));
        }
        return result;
    }

    private Map<UUID, Category> load(UUID tenantId, Set<UUID> ids) {
        if (ids.isEmpty()) {
            return new HashMap<>();
        }
        return new HashMap<>(categories.findAllByTenantIdAndIdIn(tenantId, ids).stream()
                .collect(Collectors.toMap(Category::getId, Function.identity())));
    }

    private static void add(List<String> codes, String code) {
        if (code != null && !codes.contains(code)) {
            codes.add(code);
        }
    }
}
