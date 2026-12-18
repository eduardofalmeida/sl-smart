package com.slsmart.dining.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

import com.slsmart.dining.domain.DiningTable;
import com.slsmart.dining.domain.TableStatus;
import com.slsmart.dining.dto.DiningTableRequest;
import com.slsmart.dining.dto.TableLayoutRequest;
import com.slsmart.dining.repository.DiningTableRepository;
import com.slsmart.dining.repository.TabRepository;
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
class DiningTableServiceTest {

    @Mock
    private DiningTableRepository tables;
    @Mock
    private TabRepository tabs;
    @Mock
    private CrossTenantGuard crossTenantGuard;
    @Mock
    private ApplicationEventPublisher events;

    private DiningTableService service;
    private final UUID tenantId = UUID.randomUUID();
    private final UUID storeId = UUID.randomUUID();

    @BeforeEach
    void setUp() {
        service = new DiningTableService(tables, tabs, crossTenantGuard, events);
        TenantContext.enterTenant(tenantId);
        StoreContext.set(storeId);
    }

    @AfterEach
    void tearDown() {
        TenantContext.clear();
        StoreContext.clear();
    }

    @Test
    void createUpdateLayoutReserveAndDeactivate() {
        when(tables.nameInUse(storeId, "Mesa 1", null)).thenReturn(true);
        assertThatThrownBy(() -> service.create(new DiningTableRequest("Mesa 1", 4, null, null, null)))
                .isInstanceOf(ApiException.class);

        DiningTable table = new DiningTable(tenantId, storeId, "Mesa 1", 4, 40, 40);
        ReflectionTestUtils.setField(table, "version", 0L);
        when(tables.nameInUse(storeId, "Mesa 1", null)).thenReturn(false);
        when(tables.maxPosY(storeId)).thenReturn(0);
        when(tables.saveAndFlush(any())).thenAnswer(inv -> inv.getArgument(0));
        assertThat(service.create(new DiningTableRequest("Mesa 1", 4, null, null, null)).name()).isEqualTo("Mesa 1");

        when(tables.findByIdAndStoreId(table.getId(), storeId)).thenReturn(Optional.of(table));
        when(tables.nameInUse(storeId, "Mesa A", table.getId())).thenReturn(false);
        when(tables.saveAndFlush(table)).thenReturn(table);
        assertThat(service.update(table.getId(), new DiningTableRequest("Mesa A", 6, 10, 20, 0L)).seats()).isEqualTo(6);

        when(tables.lockById(table.getId())).thenReturn(Optional.of(table));
        assertThat(service.reserve(table.getId()).status()).isEqualTo(TableStatus.RESERVED);
        assertThat(service.unreserve(table.getId()).status()).isEqualTo(TableStatus.FREE);

        when(tables.findByStoreIdOrderByNameAsc(storeId)).thenReturn(List.of(table));
        when(tabs.findByStoreIdAndStatusIn(any(), any())).thenReturn(List.of());
        service.layout(new TableLayoutRequest(List.of(new TableLayoutRequest.Position(table.getId(), 80, 90, 0L))));
        assertThat(service.list()).hasSize(1);

        assertThat(service.deactivate(table.getId()).active()).isFalse();
        assertThat(service.activate(table.getId()).active()).isTrue();
        table.syncWithTabs(1, 0);
        assertThat(table.getStatus()).isEqualTo(TableStatus.OCCUPIED);
        assertThatThrownBy(() -> service.deactivate(table.getId())).isInstanceOf(BusinessRuleException.class);
    }
}
