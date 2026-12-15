package com.slsmart.customers.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.slsmart.customers.domain.CreditKind;
import com.slsmart.customers.domain.Customer;
import com.slsmart.customers.domain.CustomerCredit;
import com.slsmart.customers.domain.LoyaltyAccount;
import com.slsmart.customers.domain.LoyaltyKind;
import com.slsmart.customers.domain.LoyaltyTransaction;
import com.slsmart.customers.dto.LedgerAdjustRequest;
import com.slsmart.customers.dto.LoyaltyAdjustRequest;
import com.slsmart.customers.repository.CustomerCreditRepository;
import com.slsmart.customers.repository.LoyaltyAccountRepository;
import com.slsmart.customers.repository.LoyaltyTransactionRepository;
import com.slsmart.shared.exception.BusinessRuleException;
import com.slsmart.shared.tenant.TenantContext;
import com.slsmart.tenant.domain.Tenant;
import com.slsmart.tenant.repository.TenantRepository;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class CustomerLedgerServiceTest {

    @Mock
    private CustomerService customers;
    @Mock
    private LoyaltyAccountRepository loyaltyAccounts;
    @Mock
    private LoyaltyTransactionRepository loyaltyTransactions;
    @Mock
    private CustomerCreditRepository credits;
    @Mock
    private TenantRepository tenants;

    private CustomerLedgerService service;
    private Tenant company;
    private final UUID tenantId = UUID.randomUUID();
    private Customer customer;

    @BeforeEach
    void setUp() {
        service = new CustomerLedgerService(customers, loyaltyAccounts, loyaltyTransactions, credits, tenants);
        company = new Tenant("Empresa", "Empresa", "11222333000181", "America/Sao_Paulo");
        when(tenants.findById(tenantId)).thenReturn(Optional.of(company));
        TenantContext.enterTenant(tenantId);
        customer = new Customer(tenantId, "Maria", "39053344705", null, null, null, new BigDecimal("50.00"), false,
                Instant.parse("2026-10-30T15:00:00Z"));
    }

    @AfterEach
    void tearDown() {
        TenantContext.clear();
    }

    @Test
    void earnChargeReverseAndRejectOverLimit() {
        when(customers.requireActive(customer.getId())).thenReturn(customer);
        when(customers.load(customer.getId())).thenReturn(customer);
        when(customers.loyaltyOf(customer.getId())).thenReturn(new LoyaltyAccount(tenantId, customer.getId()));
        when(loyaltyAccounts.save(any())).thenAnswer(invocation -> invocation.getArgument(0));
        when(loyaltyTransactions.save(any())).thenAnswer(invocation -> invocation.getArgument(0));
        when(loyaltyTransactions.findBySaleIdAndKind(any(), any())).thenReturn(Optional.empty());
        when(credits.balanceOf(customer.getId())).thenReturn(BigDecimal.ZERO);
        when(credits.findBySaleIdAndKind(any(), any())).thenReturn(Optional.empty());
        when(credits.save(any())).thenAnswer(invocation -> invocation.getArgument(0));
        when(customers.get(customer.getId())).thenReturn(null);

        company.configureLoyalty(true, 1);
        UUID saleId = UUID.randomUUID();
        service.earnFromSale(customer, saleId, new BigDecimal("19.90"));
        verify(loyaltyTransactions).save(any(LoyaltyTransaction.class));

        service.charge(customer, saleId, UUID.randomUUID(), new BigDecimal("20.00"), "fiado");
        verify(credits).save(any(CustomerCredit.class));

        when(credits.balanceOf(customer.getId())).thenReturn(new BigDecimal("50.00"));
        assertThatThrownBy(() -> service.charge(customer, UUID.randomUUID(), null, new BigDecimal("1.00"), "x"))
                .isInstanceOf(BusinessRuleException.class);

        LoyaltyTransaction earn = new LoyaltyTransaction(tenantId, UUID.randomUUID(), customer.getId(), saleId,
                LoyaltyKind.EARN, 19, "v");
        when(loyaltyTransactions.findBySaleIdAndKind(saleId, LoyaltyKind.EARN)).thenReturn(Optional.of(earn));
        when(loyaltyTransactions.findBySaleIdAndKind(saleId, LoyaltyKind.REVERSAL)).thenReturn(Optional.empty());
        service.reverseLoyalty(saleId);

        CustomerCredit charge = new CustomerCredit(tenantId, customer.getId(), saleId, UUID.randomUUID(),
                CreditKind.CHARGE, new BigDecimal("20.00"), "f");
        when(credits.findBySaleIdAndKind(saleId, CreditKind.CHARGE)).thenReturn(Optional.of(charge));
        when(credits.findBySaleIdAndKind(saleId, CreditKind.REVERSAL)).thenReturn(Optional.empty());
        when(credits.balanceOf(customer.getId())).thenReturn(new BigDecimal("20.00"));
        service.reverseCharge(saleId);

        when(credits.balanceOf(customer.getId())).thenReturn(BigDecimal.ZERO);
        service.adjustCredit(customer.getId(), new LedgerAdjustRequest(new BigDecimal("10.00"), "ajuste"));
        service.adjustLoyalty(customer.getId(), new LoyaltyAdjustRequest(5, "bonus"));
        assertThat(service.balance(customer.getId())).isEqualByComparingTo("0.00");
        assertThatThrownBy(() -> service.adjustCredit(customer.getId(), new LedgerAdjustRequest(BigDecimal.ZERO, null)))
                .isInstanceOf(BusinessRuleException.class);
        assertThatThrownBy(() -> service.adjustLoyalty(customer.getId(), new LoyaltyAdjustRequest(0, null)))
                .isInstanceOf(BusinessRuleException.class);
    }

    @Test
    void programaDesligadoNaoGeraPonto() {
        assertThat(company.isLoyaltyEnabled()).isFalse();
        service.earnFromSale(customer, UUID.randomUUID(), new BigDecimal("50.00"));
        verify(loyaltyTransactions, never()).save(any());
        assertThat(service.pointsFor(new BigDecimal("50.00"))).isZero();
    }

    @Test
    void cadaPontoValeOsReaisConfigurados() {
        company.configureLoyalty(true, 10);
        assertThat(service.pointsFor(new BigDecimal("25.90"))).isEqualTo(2);
        assertThat(service.discountFor(2)).isEqualByComparingTo("20.00");
    }
}
