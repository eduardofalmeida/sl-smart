package com.slsmart.inventory.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

import com.slsmart.inventory.domain.Supplier;
import com.slsmart.inventory.dto.SupplierRequest;
import com.slsmart.inventory.repository.SupplierRepository;
import com.slsmart.shared.dto.AddressMapper;
import com.slsmart.shared.exception.ApiException;
import com.slsmart.shared.exception.BusinessRuleException;
import com.slsmart.shared.exception.ErrorCode;
import com.slsmart.shared.exception.ResourceNotFoundException;
import com.slsmart.shared.tenant.CrossTenantGuard;
import com.slsmart.shared.tenant.TenantContext;
import com.slsmart.support.Cnpjs;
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
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.test.util.ReflectionTestUtils;

@ExtendWith(MockitoExtension.class)
class SupplierServiceTest {

    @Mock
    private SupplierRepository repository;
    @Mock
    private AddressMapper addresses;
    @Mock
    private CrossTenantGuard crossTenantGuard;
    @Mock
    private ApplicationEventPublisher events;

    private SupplierService service;
    private final UUID tenantId = UUID.randomUUID();

    @BeforeEach
    void setUp() {
        service = new SupplierService(repository, addresses, crossTenantGuard, events);
        TenantContext.enterTenant(tenantId);
    }

    @AfterEach
    void tearDown() {
        TenantContext.clear();
    }

    @Test
    void createUpdateListAndToggle() {
        when(repository.existsByTenantIdAndNameIgnoreCase(tenantId, "Ambev")).thenReturn(false);
        when(repository.saveAndFlush(any(Supplier.class))).thenAnswer(invocation -> invocation.getArgument(0));
        var created = service.create(new SupplierRequest("Ambev", "Ambev", Cnpjs.random(), "a@b.com", "11999999999",
                "obs", null, null));
        assertThat(created.name()).isEqualTo("Ambev");
        assertThat(created.active()).isTrue();

        Supplier stored = last(created.id());
        ReflectionTestUtils.setField(stored, "version", 1L);
        when(repository.findByIdAndTenantId(stored.getId(), tenantId)).thenReturn(Optional.of(stored));
        when(repository.existsByTenantIdAndNameIgnoreCaseAndIdNot(tenantId, "Ambev SA", stored.getId()))
                .thenReturn(false);
        when(repository.search(any(), any(), any(), any(), any()))
                .thenReturn(new PageImpl<>(List.of(stored)));

        assertThat(service.update(stored.getId(), new SupplierRequest("Ambev SA", null, null, null, null, null, null,
                1L)).name()).isEqualTo("Ambev SA");
        assertThat(service.list(null, true, PageRequest.of(0, 20)).content()).hasSize(1);
        assertThat(service.deactivate(stored.getId()).active()).isFalse();
        assertThatThrownBy(() -> service.requireActive(stored.getId())).isInstanceOf(BusinessRuleException.class);
        assertThat(service.activate(stored.getId()).active()).isTrue();
        assertThat(service.get(stored.getId()).id()).isEqualTo(stored.getId());
    }

    @Test
    void duplicateNameAndMissing() {
        when(repository.existsByTenantIdAndNameIgnoreCase(tenantId, "Ambev")).thenReturn(true);
        assertThatThrownBy(() -> service.create(new SupplierRequest("Ambev", null, null, null, null, null, null, null)))
                .isInstanceOf(ApiException.class)
                .extracting(ex -> ((ApiException) ex).getErrorCode())
                .isEqualTo(ErrorCode.DUPLICATE_VALUE);

        UUID id = UUID.randomUUID();
        when(repository.findByIdAndTenantId(id, tenantId)).thenReturn(Optional.empty());
        when(crossTenantGuard.notFound("SUPPLIER", id, "Fornecedor")).thenReturn(new ResourceNotFoundException("Fornecedor"));
        assertThatThrownBy(() -> service.get(id)).isInstanceOf(ResourceNotFoundException.class);
    }

    private Supplier last(UUID ignored) {
        var captor = org.mockito.ArgumentCaptor.forClass(Supplier.class);
        org.mockito.Mockito.verify(repository, org.mockito.Mockito.atLeastOnce()).saveAndFlush(captor.capture());
        return captor.getValue();
    }
}
