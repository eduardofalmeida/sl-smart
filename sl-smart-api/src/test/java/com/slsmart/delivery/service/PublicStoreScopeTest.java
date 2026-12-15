package com.slsmart.delivery.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.when;

import com.slsmart.shared.exception.ResourceNotFoundException;
import com.slsmart.shared.tenant.StoreContext;
import com.slsmart.shared.tenant.TenantContext;
import com.slsmart.tenant.domain.Store;
import com.slsmart.tenant.domain.StoreType;
import com.slsmart.tenant.repository.StoreRepository;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class PublicStoreScopeTest {

    @Mock private StoreRepository stores;
    private PublicStoreScope scope;
    private final UUID tenantId = UUID.randomUUID();
    private final UUID storeId = UUID.randomUUID();

    @BeforeEach
    void setUp() {
        scope = new PublicStoreScope(stores);
    }

    @AfterEach
    void tearDown() {
        TenantContext.clear();
        StoreContext.clear();
    }

    @Test
    void runsActionInsideTenantAndClearsStoreContext() {
        Store store = new Store(tenantId, "Centro", "centro", StoreType.ADEGA, "America/Sao_Paulo");
        org.springframework.test.util.ReflectionTestUtils.setField(store, "id", storeId);
        when(stores.findBySlugIgnoreCase("centro")).thenReturn(Optional.of(store));

        AtomicReference<UUID> seenStore = new AtomicReference<>();
        AtomicReference<UUID> seenTenant = new AtomicReference<>();
        String result = scope.run("centro", found -> {
            seenStore.set(StoreContext.requireStoreId());
            seenTenant.set(TenantContext.requireTenantId());
            return found.getName();
        });

        assertThat(result).isEqualTo("Centro");
        assertThat(seenStore.get()).isEqualTo(storeId);
        assertThat(seenTenant.get()).isEqualTo(tenantId);
        assertThat(StoreContext.currentStoreId()).isEmpty();
    }

    @Test
    void rejectsUnknownSlug() {
        when(stores.findBySlugIgnoreCase("x")).thenReturn(Optional.empty());
        assertThatThrownBy(() -> scope.run("x", store -> "ok"))
                .isInstanceOf(ResourceNotFoundException.class);
    }
}
