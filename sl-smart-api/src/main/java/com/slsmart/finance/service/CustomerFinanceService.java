package com.slsmart.finance.service;

import com.slsmart.customers.domain.Customer;
import com.slsmart.customers.service.CustomerLedgerService;
import com.slsmart.customers.service.CustomerService;
import com.slsmart.delivery.domain.StoreSettings;
import com.slsmart.delivery.repository.StoreSettingsRepository;
import com.slsmart.finance.domain.Commission;
import com.slsmart.finance.repository.CommissionRepository;
import com.slsmart.inventory.domain.PurchaseOrder;
import com.slsmart.sales.domain.Payment;
import com.slsmart.sales.domain.PaymentKind;
import com.slsmart.sales.domain.Sale;
import com.slsmart.shared.exception.BusinessRuleException;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class CustomerFinanceService {

    private final CustomerService customers;
    private final CustomerLedgerService ledger;
    private final AccountService accounts;
    private final CommissionRepository commissions;
    private final StoreSettingsRepository settings;

    public CustomerFinanceService(CustomerService customers, CustomerLedgerService ledger, AccountService accounts,
                                  CommissionRepository commissions, StoreSettingsRepository settings) {
        this.customers = customers;
        this.ledger = ledger;
        this.accounts = accounts;
        this.commissions = commissions;
        this.settings = settings;
    }

    @Transactional
    public void onSaleCompleted(Sale sale) {
        Customer customer = resolveCustomer(sale);
        BigDecimal storeCredit = sale.getPayments().stream()
                .filter(payment -> payment.getKind() == PaymentKind.STORE_CREDIT && payment.confirmed())
                .map(Payment::getAmount)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        if (storeCredit.signum() > 0) {
            if (customer == null) {
                throw new BusinessRuleException("Informe o cliente para vender no fiado.");
            }
            var receivable = accounts.createFromSale(customer, sale.getId(), storeCredit,
                    "Fiado da venda " + sale.getNumber());
            ledger.charge(customer, sale.getId(), receivable.getId(), storeCredit, "Venda " + sale.getNumber());
        }
        if (sale.completed() && customer != null) {
            ledger.earnFromSale(customer, sale.getId(), sale.totalWithoutServiceFee());
        }
        if (sale.completed()) {
            accrueCommission(sale);
        }
    }

    @Transactional
    public void onSaleCancelled(Sale sale) {
        ledger.reverseLoyalty(sale.getId());
        ledger.reverseCharge(sale.getId());
        accounts.cancelReceivableForSale(sale.getId());
        commissions.findBySaleId(sale.getId()).ifPresent(commission -> {
            commission.cancel();
            commissions.save(commission);
        });
    }

    @Transactional
    public void onPurchaseReceived(PurchaseOrder order, BigDecimal amount) {
        if (amount == null || amount.signum() <= 0) {
            return;
        }
        accounts.createFromPurchase(order.getSupplierId(), order.getId(), amount,
                "Compra " + order.getNumber());
    }

    private void accrueCommission(Sale sale) {
        if (commissions.findBySaleId(sale.getId()).isPresent()) {
            return;
        }
        BigDecimal percent = settings.findByStoreId(sale.getStoreId())
                .map(StoreSettings::getCommissionPercent)
                .orElse(BigDecimal.ZERO);
        if (percent == null || percent.signum() <= 0) {
            return;
        }
        BigDecimal amount = sale.totalWithoutServiceFee().multiply(percent).divide(new BigDecimal("100"), 2, RoundingMode.HALF_UP);
        if (amount.signum() <= 0) {
            return;
        }
        commissions.save(new Commission(sale.getTenantId(), sale.getStoreId(), sale.getId(), sale.getOperatorId(),
                amount));
    }

    private Customer resolveCustomer(Sale sale) {
        UUID customerId = sale.getCustomerId();
        return customerId == null ? null : customers.requireActive(customerId);
    }
}
