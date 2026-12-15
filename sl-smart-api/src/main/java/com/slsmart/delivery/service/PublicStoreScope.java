package com.slsmart.delivery.service;

import com.slsmart.shared.exception.ResourceNotFoundException;
import com.slsmart.shared.tenant.StoreContext;
import com.slsmart.shared.tenant.TenantContext;
import com.slsmart.shared.validation.Normalizers;
import com.slsmart.tenant.domain.Store;
import com.slsmart.tenant.repository.StoreRepository;
import java.util.function.Function;
import org.springframework.stereotype.Service;

/** Resolve loja pública por slug (modo sistema) e executa a ação no tenant da loja. */
@Service
public class PublicStoreScope {

    private final StoreRepository stores;

    public PublicStoreScope(StoreRepository stores) {
        this.stores = stores;
    }

    public <T> T run(String slug, Function<Store, T> action) {
        Store store = TenantContext.callAsSystem(() -> stores.findBySlugIgnoreCase(Normalizers.text(slug))
                .filter(Store::isActive)
                .orElseThrow(() -> new ResourceNotFoundException("Loja")));
        StoreContext.set(store.getId());
        try {
            return TenantContext.callInTenant(store.getTenantId(), () -> action.apply(store));
        } finally {
            StoreContext.clear();
        }
    }
}
