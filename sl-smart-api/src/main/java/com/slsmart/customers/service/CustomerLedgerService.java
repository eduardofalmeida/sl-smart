package com.slsmart.customers.service;

import com.slsmart.customers.domain.CreditKind;
import com.slsmart.customers.domain.Customer;
import com.slsmart.customers.domain.CustomerCredit;
import com.slsmart.customers.domain.LoyaltyAccount;
import com.slsmart.customers.domain.LoyaltyKind;
import com.slsmart.customers.domain.LoyaltyTransaction;
import com.slsmart.customers.dto.CustomerResponse;
import com.slsmart.customers.dto.LedgerAdjustRequest;
import com.slsmart.customers.dto.LoyaltyAdjustRequest;
import com.slsmart.customers.repository.CustomerCreditRepository;
import com.slsmart.customers.repository.LoyaltyAccountRepository;
import com.slsmart.customers.repository.LoyaltyTransactionRepository;
import com.slsmart.shared.exception.BusinessRuleException;
import com.slsmart.shared.exception.ResourceNotFoundException;
import com.slsmart.shared.tenant.TenantContext;
import com.slsmart.shared.validation.Normalizers;
import com.slsmart.tenant.domain.Tenant;
import com.slsmart.tenant.repository.TenantRepository;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class CustomerLedgerService {

    private final CustomerService customers;
    private final LoyaltyAccountRepository loyaltyAccounts;
    private final LoyaltyTransactionRepository loyaltyTransactions;
    private final CustomerCreditRepository credits;
    private final TenantRepository tenants;

    public CustomerLedgerService(CustomerService customers, LoyaltyAccountRepository loyaltyAccounts,
                                 LoyaltyTransactionRepository loyaltyTransactions, CustomerCreditRepository credits,
                                 TenantRepository tenants) {
        this.customers = customers;
        this.loyaltyAccounts = loyaltyAccounts;
        this.loyaltyTransactions = loyaltyTransactions;
        this.credits = credits;
        this.tenants = tenants;
    }

    public LoyaltyProgram program() {
        Tenant tenant = tenants.findById(TenantContext.requireTenantId())
                .orElseThrow(() -> new ResourceNotFoundException("Empresa"));
        return new LoyaltyProgram(tenant.isLoyaltyEnabled(), tenant.getLoyaltyReaisPerPoint());
    }

    /** Quantos pontos o valor gera, ou quantos cabem nele. Zero quando o programa está desligado. */
    public int pointsFor(BigDecimal amount) {
        LoyaltyProgram program = program();
        if (!program.enabled() || amount == null || amount.signum() <= 0) {
            return 0;
        }
        return amount.divide(BigDecimal.valueOf(program.reaisPerPoint()), 0, RoundingMode.DOWN).intValue();
    }

    public BigDecimal discountFor(int points) {
        if (points <= 0) {
            return BigDecimal.ZERO.setScale(2);
        }
        return BigDecimal.valueOf((long) points * program().reaisPerPoint()).setScale(2);
    }

    @Transactional
    public CustomerResponse adjustCredit(UUID customerId, LedgerAdjustRequest request) {
        if (request.amount() == null || request.amount().signum() == 0) {
            throw new BusinessRuleException("Informe um valor diferente de zero.");
        }
        Customer customer = customers.requireActive(customerId);
        postCredit(customer, null, null, CreditKind.ADJUST, request.amount(), Normalizers.text(request.notes()), false);
        return customers.get(customerId);
    }

    @Transactional
    public CustomerResponse adjustLoyalty(UUID customerId, LoyaltyAdjustRequest request) {
        if (request.points() == null || request.points() == 0) {
            throw new BusinessRuleException("Informe pontos diferentes de zero.");
        }
        Customer customer = customers.requireActive(customerId);
        postLoyalty(customer, null, LoyaltyKind.ADJUST, request.points(), Normalizers.text(request.notes()));
        return customers.get(customerId);
    }

    public void earnFromSale(Customer customer, UUID saleId, BigDecimal total) {
        int points = pointsFor(total);
        if (points <= 0 || loyaltyTransactions.findBySaleIdAndKind(saleId, LoyaltyKind.EARN).isPresent()) {
            return;
        }
        postLoyalty(customer, saleId, LoyaltyKind.EARN, points, "Venda " + saleId);
    }

    /** Debita pontos (1 ponto = R$ 1,00 de desconto no delivery). Idempotente por venda. */
    public void redeemFromSale(UUID customerId, UUID saleId, int points, String notes) {
        if (points <= 0 || loyaltyTransactions.findBySaleIdAndKind(saleId, LoyaltyKind.REDEEM).isPresent()) {
            return;
        }
        Customer customer = customers.requireActive(customerId);
        postLoyalty(customer, saleId, LoyaltyKind.REDEEM, -points, notes);
    }

    @Transactional(readOnly = true)
    public int pointsByPhone(String phone) {
        return customers.findActiveByPhone(phone)
                .map(customer -> customers.loyaltyOf(customer.getId()).getPoints())
                .orElse(0);
    }

    public void reverseLoyalty(UUID saleId) {
        loyaltyTransactions.findBySaleIdAndKind(saleId, LoyaltyKind.EARN).ifPresent(earn -> {
            if (loyaltyTransactions.findBySaleIdAndKind(saleId, LoyaltyKind.REVERSAL).isPresent()) {
                return;
            }
            Customer customer = customers.load(earn.getCustomerId());
            postLoyalty(customer, saleId, LoyaltyKind.REVERSAL, -earn.getPoints(), "Estorno da venda");
        });
        loyaltyTransactions.findBySaleIdAndKind(saleId, LoyaltyKind.REDEEM).ifPresent(redeem -> {
            boolean restored = loyaltyTransactions.findBySaleId(saleId).stream()
                    .anyMatch(row -> row.getKind() == LoyaltyKind.ADJUST
                            && "Estorno do resgate".equals(row.getNotes()));
            if (restored) {
                return;
            }
            Customer customer = customers.load(redeem.getCustomerId());
            postLoyalty(customer, saleId, LoyaltyKind.ADJUST, -redeem.getPoints(), "Estorno do resgate");
        });
    }

    public void charge(Customer customer, UUID saleId, UUID accountId, BigDecimal amount, String notes) {
        if (credits.findBySaleIdAndKind(saleId, CreditKind.CHARGE).isPresent()) {
            return;
        }
        postCredit(customer, saleId, accountId, CreditKind.CHARGE, amount, notes, true);
    }

    public void reverseCharge(UUID saleId) {
        credits.findBySaleIdAndKind(saleId, CreditKind.CHARGE).ifPresent(charge -> {
            if (credits.findBySaleIdAndKind(saleId, CreditKind.REVERSAL).isPresent()) {
                return;
            }
            Customer customer = customers.load(charge.getCustomerId());
            postCredit(customer, saleId, charge.getAccountId(), CreditKind.REVERSAL, charge.getAmount().negate(),
                    "Estorno da venda", false);
        });
    }

    public void pay(Customer customer, UUID saleId, UUID accountId, BigDecimal amount, String notes) {
        postCredit(customer, saleId, accountId, CreditKind.PAYMENT, amount.negate(), notes, false);
    }

    BigDecimal balance(UUID customerId) {
        BigDecimal balance = credits.balanceOf(customerId);
        return balance == null ? BigDecimal.ZERO.setScale(2) : balance;
    }

    private void postLoyalty(Customer customer, UUID saleId, LoyaltyKind kind, int points, String notes) {
        LoyaltyAccount account = customers.loyaltyOf(customer.getId());
        account.apply(points);
        loyaltyAccounts.save(account);
        loyaltyTransactions.save(new LoyaltyTransaction(customer.getTenantId(), account.getId(), customer.getId(),
                saleId, kind, points, notes));
    }

    private void postCredit(Customer customer, UUID saleId, UUID accountId, CreditKind kind, BigDecimal amount,
                            String notes, boolean enforceLimit) {
        BigDecimal next = balance(customer.getId()).add(amount);
        if (enforceLimit && next.compareTo(customer.getCreditLimit()) > 0) {
            throw new BusinessRuleException("Limite de fiado excedido para este cliente.");
        }
        if (next.signum() < 0) {
            throw new BusinessRuleException("O pagamento é maior que o saldo em aberto do cliente.");
        }
        credits.save(new CustomerCredit(TenantContext.requireTenantId(), customer.getId(), saleId, accountId, kind,
                amount, notes));
    }
}
