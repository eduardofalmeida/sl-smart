package com.slsmart.finance.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

import com.slsmart.customers.domain.Customer;
import com.slsmart.customers.service.CustomerLedgerService;
import com.slsmart.customers.service.CustomerService;
import com.slsmart.finance.domain.AccountPayable;
import com.slsmart.finance.domain.AccountReceivable;
import com.slsmart.finance.domain.AccountStatus;
import com.slsmart.finance.domain.CategoryKind;
import com.slsmart.finance.domain.Commission;
import com.slsmart.finance.domain.CostCenter;
import com.slsmart.finance.domain.FinancialCategory;
import com.slsmart.finance.dto.AccountRequest;
import com.slsmart.finance.repository.AccountPayableRepository;
import com.slsmart.finance.repository.AccountReceivableRepository;
import com.slsmart.finance.repository.CommissionRepository;
import com.slsmart.identity.repository.AppUserRepository;
import com.slsmart.inventory.service.SupplierService;
import com.slsmart.shared.exception.BusinessRuleException;
import com.slsmart.shared.tenant.CrossTenantGuard;
import com.slsmart.shared.tenant.StoreContext;
import com.slsmart.shared.tenant.TenantContext;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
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

@ExtendWith(MockitoExtension.class)
class AccountServiceTest {

    @Mock
    private AccountReceivableRepository receivables;
    @Mock
    private AccountPayableRepository payables;
    @Mock
    private CommissionRepository commissions;
    @Mock
    private FinanceCatalogService catalog;
    @Mock
    private CustomerService customers;
    @Mock
    private CustomerLedgerService ledger;
    @Mock
    private SupplierService suppliers;
    @Mock
    private CrossTenantGuard crossTenantGuard;
    @Mock
    private ApplicationEventPublisher events;
    @Mock
    private AppUserRepository users;

    private AccountService service;
    private final UUID tenantId = UUID.randomUUID();
    private final UUID storeId = UUID.randomUUID();

    @BeforeEach
    void setUp() {
        service = new AccountService(receivables, payables, commissions, catalog, customers, ledger, suppliers,
                crossTenantGuard, events, Clock.fixed(Instant.parse("2026-10-30T15:00:00Z"), ZoneOffset.UTC), users);
        TenantContext.enterTenant(tenantId);
        StoreContext.set(storeId);
    }

    @AfterEach
    void tearDown() {
        TenantContext.clear();
        StoreContext.clear();
    }

    @Test
    void createSettleReconcileRecurrenceAndCommission() {
        Customer customer = new Customer(tenantId, "Maria", null, null, null, null, new BigDecimal("200"), false,
                Instant.parse("2026-10-30T15:00:00Z"));
        FinancialCategory category = new FinancialCategory(tenantId, "VENDAS", "Vendas", CategoryKind.INCOME);
        CostCenter center = new CostCenter(tenantId, "OPERACAO", "Operação");
        when(customers.requireActive(customer.getId())).thenReturn(customer);
        when(catalog.requireCategory(category.getId())).thenReturn(category);
        when(catalog.requireCostCenter(center.getId())).thenReturn(center);
        when(catalog.requireByCode("VENDAS")).thenReturn(category);
        when(catalog.requireByCode("CMV")).thenReturn(category);
        when(catalog.requireCenterByCode("OPERACAO")).thenReturn(center);
        when(receivables.saveAndFlush(any(AccountReceivable.class))).thenAnswer(inv -> inv.getArgument(0));
        when(receivables.save(any(AccountReceivable.class))).thenAnswer(inv -> inv.getArgument(0));
        when(payables.saveAndFlush(any(AccountPayable.class))).thenAnswer(inv -> inv.getArgument(0));
        when(payables.save(any(AccountPayable.class))).thenAnswer(inv -> inv.getArgument(0));

        var ar = service.createReceivable(new AccountRequest(customer.getId(), null, category.getId(), center.getId(),
                "Fiado", new BigDecimal("30.00"), LocalDate.of(2026, 11, 15), 30, "boleto.pdf", null));
        assertThat(ar.status()).isEqualTo(AccountStatus.OPEN);
        AccountReceivable openAr = lastReceivable();
        when(receivables.findByIdAndTenantId(openAr.getId(), tenantId)).thenReturn(Optional.of(openAr));
        assertThat(service.settleReceivable(openAr.getId()).status()).isEqualTo(AccountStatus.SETTLED);
        when(receivables.findByIdAndTenantId(openAr.getId(), tenantId)).thenReturn(Optional.of(openAr));
        assertThat(service.reconcileReceivable(openAr.getId()).reconciledAt()).isNotNull();

        var ap = service.createPayable(new AccountRequest(null, null, category.getId(), center.getId(), "Aluguel",
                new BigDecimal("80.00"), LocalDate.of(2026, 11, 10), 30, null, null));
        AccountPayable openAp = lastPayable();
        when(payables.findByIdAndTenantId(openAp.getId(), tenantId)).thenReturn(Optional.of(openAp));
        assertThat(service.settlePayable(openAp.getId()).status()).isEqualTo(AccountStatus.SETTLED);
        when(payables.findByIdAndTenantId(openAp.getId(), tenantId)).thenReturn(Optional.of(openAp));
        assertThat(service.reconcilePayable(openAp.getId()).reconciledAt()).isNotNull();

        when(receivables.findByStoreId(any(), any())).thenReturn(new PageImpl<>(List.of(openAr)));
        when(payables.findByStoreId(any(), any())).thenReturn(new PageImpl<>(List.of(openAp)));
        assertThat(service.listReceivables(null, null, false, PageRequest.of(0, 20)).content()).hasSize(1);
        assertThat(service.listPayables(null, null, false, PageRequest.of(0, 20)).content()).hasSize(1);

        Commission commission = new Commission(tenantId, storeId, UUID.randomUUID(), UUID.randomUUID(),
                new BigDecimal("5.00"));
        when(commissions.findByStoreId(any(), any())).thenReturn(new PageImpl<>(List.of(commission)));
        when(commissions.findByIdAndTenantId(commission.getId(), tenantId)).thenReturn(Optional.of(commission));
        when(commissions.saveAndFlush(commission)).thenReturn(commission);
        assertThat(service.listCommissions(null, null, PageRequest.of(0, 20)).content()).hasSize(1);
        assertThat(service.settleCommission(commission.getId()).status()).isEqualTo(AccountStatus.SETTLED);

        when(receivables.findBySaleId(any())).thenReturn(Optional.empty());
        assertThat(service.createFromSale(customer, UUID.randomUUID(), new BigDecimal("12.00"), "venda").open()).isTrue();
        service.cancelReceivableForSale(UUID.randomUUID());
        assertThat(service.createFromPurchase(UUID.randomUUID(), UUID.randomUUID(), new BigDecimal("40.00"), "compra")
                .open()).isTrue();
        assertThatThrownBy(() -> service.createReceivable(new AccountRequest(null, null, category.getId(), null, "x",
                new BigDecimal("10.00"), LocalDate.now(), null, null, null)))
                .isInstanceOf(BusinessRuleException.class);
    }

    private AccountReceivable lastReceivable() {
        var captor = org.mockito.ArgumentCaptor.forClass(AccountReceivable.class);
        org.mockito.Mockito.verify(receivables, org.mockito.Mockito.atLeastOnce()).saveAndFlush(captor.capture());
        return captor.getValue();
    }

    private AccountPayable lastPayable() {
        var captor = org.mockito.ArgumentCaptor.forClass(AccountPayable.class);
        org.mockito.Mockito.verify(payables, org.mockito.Mockito.atLeastOnce()).saveAndFlush(captor.capture());
        return captor.getValue();
    }
}
