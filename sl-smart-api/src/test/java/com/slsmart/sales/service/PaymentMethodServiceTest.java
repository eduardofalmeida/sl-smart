package com.slsmart.sales.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.slsmart.sales.domain.PaymentKind;
import com.slsmart.sales.domain.PaymentMethod;
import com.slsmart.sales.dto.PaymentMethodRequest;
import com.slsmart.sales.repository.PaymentMethodRepository;
import com.slsmart.shared.exception.ApiException;
import com.slsmart.shared.exception.BusinessRuleException;
import com.slsmart.shared.tenant.TenantContext;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.test.util.ReflectionTestUtils;

@ExtendWith(MockitoExtension.class)
class PaymentMethodServiceTest {

    @Mock
    private PaymentMethodRepository repository;
    @Mock
    private com.slsmart.shared.tenant.CrossTenantGuard crossTenantGuard;
    @Mock
    private ApplicationEventPublisher events;

    private PaymentMethodService service;
    private final UUID tenantId = UUID.randomUUID();

    @BeforeEach
    void setUp() {
        service = new PaymentMethodService(repository, crossTenantGuard, events);
        TenantContext.enterTenant(tenantId);
    }

    @AfterEach
    void tearDown() {
        TenantContext.clear();
    }

    @Test
    void firstListSeedsDefaultsAndPixAlwaysRequiresConfirmation() {
        when(repository.findByTenantIdOrderBySortOrderAscNameAsc(tenantId)).thenReturn(List.of());
        assertThat(service.list()).isEmpty();
        ArgumentCaptor<PaymentMethod> saved = ArgumentCaptor.forClass(PaymentMethod.class);
        verify(repository, times(PaymentMethodService.DEFAULTS.size())).save(saved.capture());
        assertThat(saved.getAllValues()).extracting(PaymentMethod::getName)
                .contains("PIX", "Débito Visa", "Crédito Elo", "Crédito American Express", "Alelo", "VR",
                        "Pluxee", "Ticket", "Ben", "Vale-alimentação", "Fiado");
        PaymentMethod seededPix = saved.getAllValues().stream().filter(method -> method.getName().equals("PIX")).findFirst()
                .orElseThrow();
        assertThat(seededPix.isRequiresConfirmation()).isTrue();
        assertThat(seededPix.getKind()).isEqualTo(PaymentKind.PIX);

        when(repository.nameInUse(tenantId, "PIX Loja", null)).thenReturn(false);
        PaymentMethod pix = new PaymentMethod(tenantId, "PIX Loja", PaymentKind.PIX, false, true, 1);
        when(repository.saveAndFlush(any())).thenReturn(pix);
        assertThat(service.create(new PaymentMethodRequest("PIX Loja", PaymentKind.PIX, false, false, 1, null))
                .requiresConfirmation()).isTrue();
    }

    @Test
    void updateActivateDeactivateAndRequireActive() {
        PaymentMethod debit = new PaymentMethod(tenantId, "Débito", PaymentKind.DEBIT, false, false, 2);
        ReflectionTestUtils.setField(debit, "version", 0L);
        when(repository.findByIdAndTenantId(debit.getId(), tenantId)).thenReturn(java.util.Optional.of(debit));
        when(repository.nameInUse(tenantId, "Cartão débito", debit.getId())).thenReturn(false);
        when(repository.saveAndFlush(debit)).thenReturn(debit);
        assertThat(service.update(debit.getId(),
                new PaymentMethodRequest("Cartão débito", PaymentKind.DEBIT, false, false, 2, debit.getVersion()))
                .name()).isEqualTo("Cartão débito");
        assertThat(service.deactivate(debit.getId()).active()).isFalse();
        assertThatThrownBy(() -> service.requireActive(debit.getId())).isInstanceOf(BusinessRuleException.class);
        assertThat(service.activate(debit.getId()).active()).isTrue();
        assertThat(service.requireActive(debit.getId()).isActive()).isTrue();
        when(repository.findByTenantIdOrderBySortOrderAscNameAsc(tenantId)).thenReturn(List.of(debit));
        assertThat(service.list()).hasSize(1);
        when(repository.nameInUse(tenantId, "Débito", null)).thenReturn(true);
        assertThatThrownBy(() -> service.create(new PaymentMethodRequest("Débito", PaymentKind.DEBIT, false, false, 0, null)))
                .isInstanceOf(ApiException.class);
    }

    @Test
    void completaOQueFaltaSemDuplicarNomeExistente() {
        PaymentMethod cash = new PaymentMethod(tenantId, "dinheiro", PaymentKind.CASH, true, false, 8);
        when(repository.findByTenantIdOrderBySortOrderAscNameAsc(tenantId)).thenReturn(List.of(cash));

        assertThat(service.list()).hasSize(1);
        assertThat(cash.getSortOrder()).isZero();

        ArgumentCaptor<PaymentMethod> saved = ArgumentCaptor.forClass(PaymentMethod.class);
        verify(repository, times(PaymentMethodService.DEFAULTS.size() - 1)).save(saved.capture());
        assertThat(saved.getAllValues()).extracting(PaymentMethod::getName).doesNotContain("Dinheiro", "dinheiro");
    }

    @Test
    void assertOfflineAllowedAcceptsCashAndRejectsPix() {
        PaymentMethod cash = new PaymentMethod(tenantId, "Dinheiro", PaymentKind.CASH, true, false, 0);
        ReflectionTestUtils.setField(cash, "id", UUID.randomUUID());
        when(repository.findByIdAndTenantId(cash.getId(), tenantId)).thenReturn(java.util.Optional.of(cash));
        service.assertOfflineAllowed(cash.getId());

        PaymentMethod pix = new PaymentMethod(tenantId, "PIX", PaymentKind.PIX, false, true, 1);
        ReflectionTestUtils.setField(pix, "id", UUID.randomUUID());
        when(repository.findByIdAndTenantId(pix.getId(), tenantId)).thenReturn(java.util.Optional.of(pix));
        assertThatThrownBy(() -> service.assertOfflineAllowed(pix.getId())).isInstanceOf(BusinessRuleException.class);
    }
}
