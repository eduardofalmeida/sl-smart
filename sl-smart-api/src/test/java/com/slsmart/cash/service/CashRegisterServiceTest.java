package com.slsmart.cash.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.slsmart.cash.domain.CashRegister;
import com.slsmart.cash.dto.CashRegisterRequest;
import com.slsmart.cash.repository.CashRegisterRepository;
import com.slsmart.shared.exception.ApiException;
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
class CashRegisterServiceTest {

    @Mock
    private CashRegisterRepository repository;
    @Mock
    private com.slsmart.shared.tenant.CrossTenantGuard crossTenantGuard;
    @Mock
    private ApplicationEventPublisher events;

    private CashRegisterService service;
    private final UUID tenantId = UUID.randomUUID();
    private final UUID storeId = UUID.randomUUID();

    @BeforeEach
    void setUp() {
        service = new CashRegisterService(repository, crossTenantGuard, events);
        TenantContext.enterTenant(tenantId);
        StoreContext.set(storeId);
    }

    @AfterEach
    void tearDown() {
        TenantContext.clear();
        StoreContext.clear();
    }

    @Test
    void createRejectsDuplicateNameAndLists() {
        when(repository.nameInUse(storeId, "PDV 1", null)).thenReturn(true);
        assertThatThrownBy(() -> service.create(new CashRegisterRequest("PDV 1", null)))
                .isInstanceOf(ApiException.class);

        CashRegister register = new CashRegister(tenantId, storeId, "PDV 1");
        when(repository.nameInUse(storeId, "PDV 1", null)).thenReturn(false);
        when(repository.saveAndFlush(any())).thenReturn(register);
        assertThat(service.create(new CashRegisterRequest("PDV 1", null)).name()).isEqualTo("PDV 1");
        verify(events).publishEvent(any(Object.class));

        when(repository.findByStoreIdOrderByNameAsc(storeId)).thenReturn(List.of(register));
        assertThat(service.list()).hasSize(1);

        when(repository.findByIdAndStoreId(register.getId(), storeId)).thenReturn(Optional.of(register));
        when(repository.saveAndFlush(register)).thenReturn(register);
        assertThat(service.activate(register.getId()).active()).isTrue();
        register.deactivate();
        assertThat(service.deactivate(register.getId()).active()).isFalse();
        assertThat(service.activate(register.getId()).active()).isTrue();
    }

    @Test
    void updateRenamesWhenVersionMatches() {
        CashRegister register = new CashRegister(tenantId, storeId, "PDV 1");
        ReflectionTestUtils.setField(register, "version", 0L);
        when(repository.findByIdAndStoreId(register.getId(), storeId)).thenReturn(Optional.of(register));
        when(repository.nameInUse(storeId, "PDV 2", register.getId())).thenReturn(false);
        when(repository.saveAndFlush(register)).thenReturn(register);
        assertThat(service.update(register.getId(), new CashRegisterRequest("PDV 2", register.getVersion())).name())
                .isEqualTo("PDV 2");
        when(repository.nameInUse(storeId, "PDV 3", register.getId())).thenReturn(true);
        assertThatThrownBy(() -> service.update(register.getId(), new CashRegisterRequest("PDV 3", register.getVersion())))
                .isInstanceOf(ApiException.class);
    }
}
