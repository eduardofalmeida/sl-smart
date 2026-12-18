package com.slsmart.dining.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.slsmart.dining.dto.ServiceFeeSettingsRequest;
import com.slsmart.dining.dto.ServiceFeeSettingsResponse;
import com.slsmart.shared.audit.AuditActions;
import com.slsmart.shared.audit.AuditEvent;
import com.slsmart.shared.exception.ResourceNotFoundException;
import com.slsmart.shared.tenant.CrossTenantGuard;
import com.slsmart.shared.tenant.StoreContext;
import com.slsmart.shared.tenant.TenantContext;
import com.slsmart.tenant.domain.Store;
import com.slsmart.tenant.domain.StoreType;
import com.slsmart.tenant.repository.StoreRepository;
import java.math.BigDecimal;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.test.util.ReflectionTestUtils;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class ServiceFeeSettingsServiceTest {

    @Mock
    private StoreRepository stores;
    @Mock
    private CrossTenantGuard crossTenantGuard;
    @Mock
    private ApplicationEventPublisher events;

    private ServiceFeeSettingsService service;
    private final UUID tenantId = UUID.randomUUID();
    private final UUID storeId = UUID.randomUUID();

    @BeforeEach
    void setUp() {
        service = new ServiceFeeSettingsService(stores, crossTenantGuard, events);
        TenantContext.enterTenant(tenantId);
        StoreContext.set(storeId);
        when(stores.saveAndFlush(any(Store.class))).thenAnswer(invocation -> invocation.getArgument(0));
        when(crossTenantGuard.notFound(any(), any(), any())).thenReturn(new ResourceNotFoundException("Loja"));
    }

    @AfterEach
    void tearDown() {
        TenantContext.clear();
        StoreContext.clear();
    }

    @Test
    void newStoresChargeTenPercentExceptAdega() {
        assertThat(new Store(tenantId, "Bar", "bar", StoreType.BAR, "America/Sao_Paulo").serviceFeeForNewTab())
                .isEqualByComparingTo("10.00");
        assertThat(new Store(tenantId, "Adega", "adega", StoreType.ADEGA, "America/Sao_Paulo").serviceFeeForNewTab())
                .isNull();
    }

    @Test
    void updatesAndAuditsTheActiveStore() {
        Store store = store(StoreType.ADEGA);
        assertThat(service.get().enabled()).isFalse();

        ServiceFeeSettingsResponse response = service.update(new ServiceFeeSettingsRequest(true, new BigDecimal("12.5")));

        assertThat(response.enabled()).isTrue();
        assertThat(response.percent()).isEqualByComparingTo("12.50");
        assertThat(service.percentForNewTab(storeId)).isEqualByComparingTo("12.50");
        ArgumentCaptor<AuditEvent> audit = ArgumentCaptor.forClass(AuditEvent.class);
        verify(events).publishEvent(audit.capture());
        assertThat(audit.getValue().action()).isEqualTo(AuditActions.SERVICE_FEE_SETTINGS_UPDATED);

        service.update(new ServiceFeeSettingsRequest(true, BigDecimal.ZERO));
        assertThat(service.percentForNewTab(storeId)).as("0% não cobra").isNull();
        service.update(new ServiceFeeSettingsRequest(false, BigDecimal.TEN));
        assertThat(service.percentForNewTab(storeId)).isNull();
        assertThat(store.getServiceFeePercent()).isEqualByComparingTo("10.00");
    }

    @Test
    void unknownStoreIsNotFound() {
        when(stores.findByIdAndTenantId(storeId, tenantId)).thenReturn(Optional.empty());
        assertThatThrownBy(() -> service.get()).isInstanceOf(ResourceNotFoundException.class);
        assertThat(service.percentForNewTab(storeId)).isNull();
    }

    private Store store(StoreType type) {
        Store store = new Store(tenantId, "Loja", "loja", type, "America/Sao_Paulo");
        ReflectionTestUtils.setField(store, "id", storeId);
        when(stores.findByIdAndTenantId(storeId, tenantId)).thenReturn(Optional.of(store));
        return store;
    }
}
