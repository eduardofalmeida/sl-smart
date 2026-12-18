package com.slsmart.kitchen.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

import com.slsmart.kitchen.domain.KitchenStation;
import com.slsmart.kitchen.dto.KitchenStationRequest;
import com.slsmart.kitchen.repository.KitchenStationRepository;
import com.slsmart.shared.exception.ApiException;
import com.slsmart.shared.exception.BusinessRuleException;
import com.slsmart.shared.tenant.CrossTenantGuard;
import com.slsmart.shared.tenant.StoreContext;
import com.slsmart.shared.tenant.TenantContext;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.test.util.ReflectionTestUtils;

@ExtendWith(MockitoExtension.class)
class KitchenStationServiceTest {

    @Mock
    private KitchenStationRepository stations;
    @Mock
    private CrossTenantGuard crossTenantGuard;
    @Mock
    private ApplicationEventPublisher events;

    private KitchenStationService service;
    private final UUID tenantId = UUID.randomUUID();
    private final UUID storeId = UUID.randomUUID();

    @BeforeEach
    void setUp() {
        service = new KitchenStationService(stations, crossTenantGuard, events);
        TenantContext.enterTenant(tenantId);
        StoreContext.set(storeId);
    }

    @AfterEach
    void tearDown() {
        TenantContext.clear();
        StoreContext.clear();
    }

    @Test
    void activeByCodeIgnoresInactiveStations() {
        KitchenStation kitchen = new KitchenStation(tenantId, storeId, "Cozinha", "KITCHEN", 15, 0);
        KitchenStation bar = new KitchenStation(tenantId, storeId, "Bar", "BAR", 8, 3);
        bar.deactivate();
        when(stations.countByStoreId(storeId)).thenReturn(2L);
        when(stations.findByStoreIdOrderBySortOrderAscNameAsc(storeId)).thenReturn(List.of(kitchen, bar));

        assertThat(service.activeByCode()).containsOnlyKeys("KITCHEN").containsEntry("KITCHEN", kitchen);
    }

    @Test
    void seedsOnFirstListAndRejectsDuplicate() {
        when(stations.countByStoreId(storeId)).thenReturn(0L);
        when(stations.findByStoreIdOrderBySortOrderAscNameAsc(storeId)).thenReturn(List.of(
                new KitchenStation(tenantId, storeId, "Cozinha", "KITCHEN", 15, 0)));
        assertThat(service.list()).hasSize(1);

        when(stations.countByStoreId(storeId)).thenReturn(1L);
        when(stations.nameInUse(storeId, "Bar", null)).thenReturn(true);
        assertThatThrownBy(() -> service.create(new KitchenStationRequest("Bar", "BAR", 8, 1, null)))
                .isInstanceOf(ApiException.class);

        KitchenStation station = new KitchenStation(tenantId, storeId, "Bar", "BAR", 8, 1);
        ReflectionTestUtils.setField(station, "version", 0L);
        when(stations.nameInUse(storeId, "Barzinho", station.getId())).thenReturn(false);
        when(stations.codeInUse(storeId, "BAR", station.getId())).thenReturn(false);
        when(stations.findByIdAndStoreId(station.getId(), storeId)).thenReturn(Optional.of(station));
        when(stations.saveAndFlush(station)).thenReturn(station);
        assertThat(service.update(station.getId(), new KitchenStationRequest("Barzinho", "BAR", 10, 2, 0L)).name())
                .isEqualTo("Barzinho");
        assertThatThrownBy(() -> service.update(station.getId(),
                new KitchenStationRequest("Barzinho", "OTHER", 10, 2, 0L)))
                .isInstanceOf(BusinessRuleException.class);

        assertThat(service.deactivate(station.getId()).active()).isFalse();
        assertThatThrownBy(() -> service.requireActive(station.getId())).isInstanceOf(BusinessRuleException.class);
        assertThat(service.activate(station.getId()).active()).isTrue();
    }
}
