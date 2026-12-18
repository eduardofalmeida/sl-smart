package com.slsmart.finance.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.slsmart.customers.domain.Customer;
import com.slsmart.customers.service.CustomerLedgerService;
import com.slsmart.customers.service.CustomerService;
import com.slsmart.delivery.domain.StoreSettings;
import com.slsmart.delivery.repository.StoreSettingsRepository;
import com.slsmart.finance.domain.AccountReceivable;
import com.slsmart.finance.domain.Commission;
import com.slsmart.finance.repository.CommissionRepository;
import com.slsmart.inventory.domain.PurchaseOrder;
import com.slsmart.sales.domain.PaymentKind;
import com.slsmart.sales.domain.PaymentMethod;
import com.slsmart.sales.domain.Sale;
import com.slsmart.shared.exception.BusinessRuleException;
import com.slsmart.shared.tenant.StoreContext;
import com.slsmart.shared.tenant.TenantContext;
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
class CustomerFinanceServiceTest {

    @Mock
    private CustomerService customers;
    @Mock
    private CustomerLedgerService ledger;
    @Mock
    private AccountService accounts;
    @Mock
    private CommissionRepository commissions;
    @Mock
    private StoreSettingsRepository settings;

    private CustomerFinanceService service;
    private final UUID tenantId = UUID.randomUUID();
    private final UUID storeId = UUID.randomUUID();

    @BeforeEach
    void setUp() {
        service = new CustomerFinanceService(customers, ledger, accounts, commissions, settings);
        TenantContext.enterTenant(tenantId);
        StoreContext.set(storeId);
    }

    @AfterEach
    void tearDown() {
        TenantContext.clear();
        StoreContext.clear();
    }

    @Test
    void salePurchaseAndCancelHooks() {
        Customer customer = new Customer(tenantId, "Maria", "39053344705", null, null, null, new BigDecimal("200"),
                false, Instant.parse("2026-10-30T15:00:00Z"));
        Sale sale = completedSale(customer.getId());
        PaymentMethod method = new PaymentMethod(tenantId, "Fiado", PaymentKind.STORE_CREDIT, false, false, 5);
        sale.addPayment(method, new BigDecimal("10.00"), null);
        sale.refreshPaymentState();
        when(customers.requireActive(customer.getId())).thenReturn(customer);
        when(accounts.createFromSale(eq(customer), eq(sale.getId()), any(), any()))
                .thenReturn(new AccountReceivable(tenantId, storeId, customer.getId(), UUID.randomUUID(),
                        UUID.randomUUID(), sale.getId(), "Fiado", new BigDecimal("10.00"),
                        java.time.LocalDate.of(2026, 11, 30), null, null, null));
        when(commissions.findBySaleId(sale.getId())).thenReturn(Optional.empty());
        StoreSettings storeSettings = new StoreSettings(tenantId, storeId);
        storeSettings.setCommissionPercent(new BigDecimal("10.00"));
        when(settings.findByStoreId(storeId)).thenReturn(Optional.of(storeSettings));

        service.onSaleCompleted(sale);
        verify(ledger).charge(eq(customer), eq(sale.getId()), any(), eq(new BigDecimal("10.00")), any());
        verify(ledger).earnFromSale(customer, sale.getId(), sale.getTotal());
        verify(commissions).save(any(Commission.class));

        service.onSaleCancelled(sale);
        verify(ledger).reverseLoyalty(sale.getId());
        verify(ledger).reverseCharge(sale.getId());
        verify(accounts).cancelReceivableForSale(sale.getId());

        PurchaseOrder order = new PurchaseOrder(tenantId, storeId, UUID.randomUUID(), "C-1", null, null);
        service.onPurchaseReceived(order, new BigDecimal("40.00"));
        verify(accounts).createFromPurchase(eq(order.getSupplierId()), eq(order.getId()), eq(new BigDecimal("40.00")),
                any());
        service.onPurchaseReceived(order, BigDecimal.ZERO);
        verify(accounts, never()).createFromPurchase(any(), any(), eq(BigDecimal.ZERO), any());
    }

    @Test
    void storeCreditRequiresCustomer() {
        Sale sale = completedSale(null);
        PaymentMethod method = new PaymentMethod(tenantId, "Fiado", PaymentKind.STORE_CREDIT, false, false, 5);
        sale.addPayment(method, new BigDecimal("10.00"), null);
        sale.refreshPaymentState();
        assertThatThrownBy(() -> service.onSaleCompleted(sale)).isInstanceOf(BusinessRuleException.class);
    }

    @Test
    void serviceFeeEarnsNeitherPointsNorCommission() {
        Customer customer = new Customer(tenantId, "Maria", "39053344705", null, null, null, new BigDecimal("200"),
                false, Instant.parse("2026-10-30T15:00:00Z"));
        Sale sale = new Sale(tenantId, storeId, UUID.randomUUID(), "V-2", UUID.randomUUID(), null, null);
        sale.addItem(UUID.randomUUID(), UUID.randomUUID(), "Prato", BigDecimal.ONE, new BigDecimal("100.00"), null);
        UUID waiter = UUID.randomUUID();
        sale.applyServiceFee(new BigDecimal("10.00"), waiter);
        sale.applyTotals(BigDecimal.ZERO, BigDecimal.ZERO);
        sale.assignCustomer(customer.getId(), "39053344705");
        sale.addPayment(new PaymentMethod(tenantId, "Dinheiro", PaymentKind.CASH, false, false, 1),
                new BigDecimal("110.00"), new BigDecimal("110.00"));
        sale.refreshPaymentState();
        assertThat(sale.getTotal()).isEqualByComparingTo("110.00");
        assertThat(sale.getWaiterId()).isEqualTo(waiter);
        when(customers.requireActive(customer.getId())).thenReturn(customer);
        when(commissions.findBySaleId(sale.getId())).thenReturn(Optional.empty());
        StoreSettings storeSettings = new StoreSettings(tenantId, storeId);
        storeSettings.setCommissionPercent(new BigDecimal("10.00"));
        when(settings.findByStoreId(storeId)).thenReturn(Optional.of(storeSettings));

        service.onSaleCompleted(sale);

        verify(ledger).earnFromSale(customer, sale.getId(), new BigDecimal("100.00"));
        org.mockito.ArgumentCaptor<Commission> commission = org.mockito.ArgumentCaptor.forClass(Commission.class);
        verify(commissions).save(commission.capture());
        assertThat(commission.getValue().getAmount()).isEqualByComparingTo("10.00");
        assertThatThrownBy(() -> sale.applyServiceFee(new BigDecimal("-1"), waiter))
                .isInstanceOf(BusinessRuleException.class);
        sale.applyServiceFee(BigDecimal.ZERO, waiter);
        assertThat(sale.getWaiterId()).as("sem taxa, sem garçom").isNull();
    }

    private Sale completedSale(UUID customerId) {
        Sale sale = new Sale(tenantId, storeId, UUID.randomUUID(), "V-1", UUID.randomUUID(), null, null);
        sale.addItem(UUID.randomUUID(), UUID.randomUUID(), "Item", BigDecimal.ONE, new BigDecimal("10.00"), null);
        sale.applyTotals(BigDecimal.ZERO, BigDecimal.ZERO);
        if (customerId != null) {
            sale.assignCustomer(customerId, "39053344705");
        }
        return sale;
    }
}
