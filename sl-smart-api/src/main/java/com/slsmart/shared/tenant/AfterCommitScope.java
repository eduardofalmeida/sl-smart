package com.slsmart.shared.tenant;

import java.util.Optional;
import java.util.UUID;
import java.util.function.Supplier;

/**
 * Escopo de tenant e loja para ouvintes {@code AFTER_COMMIT}. Nessa fase o Spring ainda considera a transação
 * ativa, então {@link TenantContext#callInTenant} recusa trocar o escopo. Quando a thread já está no mesmo
 * tenant (a requisição que fez o commit), o escopo é reaproveitado; senão, abre-se o do evento.
 * Quem grava aqui precisa de {@code REQUIRES_NEW}: a transação original já foi confirmada.
 */
public final class AfterCommitScope {

    private AfterCommitScope() {
    }

    public static <T> T call(UUID tenantId, UUID storeId, Supplier<T> action) {
        Supplier<T> inStore = () -> {
            Optional<UUID> previous = StoreContext.currentStoreId();
            StoreContext.set(storeId);
            try {
                return action.get();
            } finally {
                previous.ifPresentOrElse(StoreContext::set, StoreContext::clear);
            }
        };
        boolean sameTenant = !TenantContext.isSystem()
                && TenantContext.currentTenantId().filter(tenantId::equals).isPresent();
        return sameTenant ? inStore.get() : TenantContext.callInTenant(tenantId, inStore);
    }
}
