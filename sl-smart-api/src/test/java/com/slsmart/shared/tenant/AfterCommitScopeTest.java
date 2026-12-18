package com.slsmart.shared.tenant;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.transaction.support.TransactionSynchronizationManager;

class AfterCommitScopeTest {

    private final UUID tenantId = UUID.randomUUID();
    private final UUID requestStore = UUID.randomUUID();
    private final UUID eventStore = UUID.randomUUID();

    @AfterEach
    void tearDown() {
        TransactionSynchronizationManager.setActualTransactionActive(false);
        TenantContext.clear();
        StoreContext.clear();
    }

    @Test
    void reusesRequestTenantWhileCommittedTransactionIsStillBoundAndRestoresStore() {
        TenantContext.enterTenant(tenantId);
        StoreContext.set(requestStore);
        TransactionSynchronizationManager.setActualTransactionActive(true);

        String seen = AfterCommitScope.call(tenantId, eventStore,
                () -> TenantContext.requireTenantId() + "/" + StoreContext.requireStoreId());

        assertThat(seen).isEqualTo(tenantId + "/" + eventStore);
        assertThat(StoreContext.requireStoreId()).isEqualTo(requestStore);
        assertThat(TenantContext.requireTenantId()).isEqualTo(tenantId);
    }

    @Test
    void opensEventTenantOutsideTransactionAndNeverSwitchesTenantInsideOne() {
        UUID other = UUID.randomUUID();
        assertThat(AfterCommitScope.call(other, eventStore, TenantContext::requireTenantId)).isEqualTo(other);
        assertThat(TenantContext.currentTenantId()).isEmpty();
        assertThat(StoreContext.currentStoreId()).isEmpty();

        TenantContext.enterTenant(tenantId);
        TransactionSynchronizationManager.setActualTransactionActive(true);
        assertThatThrownBy(() -> AfterCommitScope.call(other, eventStore, () -> null))
                .isInstanceOf(IllegalStateException.class);
    }
}
