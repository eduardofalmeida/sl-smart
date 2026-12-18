package com.slsmart.sales.domain;

import com.slsmart.cash.domain.CashSession;
import com.slsmart.shared.domain.AuditableEntity;
import com.slsmart.shared.exception.BusinessRuleException;
import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.OneToMany;
import jakarta.persistence.OrderBy;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.TenantId;

@Entity
@Table(name = "sale")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Sale extends AuditableEntity {

    @TenantId
    @Column(name = "tenant_id", nullable = false, updatable = false)
    private UUID tenantId;

    @Column(name = "store_id", nullable = false, updatable = false)
    private UUID storeId;

    @Column(name = "session_id", nullable = false, updatable = false)
    private UUID sessionId;

    @Column(name = "tab_id", updatable = false)
    private UUID tabId;

    @Column(nullable = false, updatable = false)
    private String number;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private SaleStatus status;

    @Column(name = "operator_id", nullable = false, updatable = false)
    private UUID operatorId;

    @Column(name = "customer_id")
    private UUID customerId;

    @Column(name = "customer_document")
    private String customerDocument;

    private String notes;

    @Column(nullable = false)
    private BigDecimal subtotal;

    @Column(name = "discount_amount", nullable = false)
    private BigDecimal discountAmount;

    @Column(name = "surcharge_amount", nullable = false)
    private BigDecimal surchargeAmount;

    /** Taxa de serviço da comanda, separada do acréscimo e já somada ao total (D-124). */
    @Column(name = "service_fee_amount", nullable = false)
    private BigDecimal serviceFeeAmount;

    /** Garçom da taxa de serviço: quem abriu a comanda. */
    @Column(name = "waiter_id")
    private UUID waiterId;

    @Column(nullable = false)
    private BigDecimal total;

    @Column(name = "change_amount", nullable = false)
    private BigDecimal changeAmount;

    @Column(name = "stock_applied", nullable = false)
    private boolean stockApplied;

    /** Avisos de insumo insuficiente desta baixa (D-126); não são gravados, só voltam na resposta. */
    @jakarta.persistence.Transient
    private List<String> stockWarnings = new ArrayList<>();

    @Column(name = "cancelled_at")
    private Instant cancelledAt;

    @Column(name = "cancelled_by")
    private UUID cancelledBy;

    @Column(name = "cancel_reason")
    private String cancelReason;

    @OneToMany(mappedBy = "sale", cascade = CascadeType.ALL, orphanRemoval = true)
    @OrderBy("sortOrder")
    private List<SaleItem> items = new ArrayList<>();

    @OneToMany(mappedBy = "sale", cascade = CascadeType.ALL, orphanRemoval = true)
    private List<Payment> payments = new ArrayList<>();

    public Sale(UUID tenantId, UUID storeId, UUID sessionId, String number, UUID operatorId, String document,
                String notes) {
        this.tenantId = tenantId;
        this.storeId = storeId;
        this.sessionId = sessionId;
        this.number = number;
        this.operatorId = operatorId;
        this.customerDocument = document;
        this.notes = notes;
        this.status = SaleStatus.SUSPENDED;
        this.subtotal = BigDecimal.ZERO.setScale(2);
        this.discountAmount = BigDecimal.ZERO.setScale(2);
        this.surchargeAmount = BigDecimal.ZERO.setScale(2);
        this.serviceFeeAmount = BigDecimal.ZERO.setScale(2);
        this.total = BigDecimal.ZERO.setScale(2);
        this.changeAmount = BigDecimal.ZERO.setScale(2);
        this.stockApplied = false;
    }

    public void assignCustomer(UUID customerId, String document) {
        this.customerId = customerId;
        this.customerDocument = document;
    }

    public void linkTab(UUID tabId) {
        this.tabId = tabId;
    }

    public SaleItem addItem(UUID variantId, UUID productId, String displayName, BigDecimal quantity,
                            BigDecimal unitPrice, String notes) {
        SaleItem item = new SaleItem(this, variantId, productId, displayName, quantity, unitPrice, notes, items.size());
        items.add(item);
        return item;
    }

    public void applyTotals(BigDecimal discount, BigDecimal surcharge) {
        this.subtotal = items.stream().map(SaleItem::getLineTotal).reduce(BigDecimal.ZERO, BigDecimal::add)
                .setScale(2, java.math.RoundingMode.HALF_UP);
        this.discountAmount = CashSession.money(discount == null ? BigDecimal.ZERO : discount);
        this.surchargeAmount = CashSession.money(surcharge == null ? BigDecimal.ZERO : surcharge);
        if (discountAmount.compareTo(subtotal) > 0) {
            throw new BusinessRuleException("O desconto não pode ser maior que o subtotal.");
        }
        this.total = subtotal.subtract(discountAmount).add(surchargeAmount).add(serviceFeeAmount);
        if (total.signum() < 0) {
            throw new BusinessRuleException("O total da venda não pode ser negativo.");
        }
    }

    /** Registra a taxa de serviço antes de {@link #applyTotals}. */
    public void applyServiceFee(BigDecimal amount, UUID waiterId) {
        BigDecimal value = CashSession.money(amount == null ? BigDecimal.ZERO : amount);
        if (value.signum() < 0) {
            throw new BusinessRuleException("A taxa de serviço não pode ser negativa.");
        }
        this.serviceFeeAmount = value;
        this.waiterId = value.signum() > 0 ? waiterId : null;
    }

    /** Valor da venda sem a taxa de serviço: base de comissão e de pontos de fidelidade. */
    public BigDecimal totalWithoutServiceFee() {
        return total.subtract(serviceFeeAmount);
    }

    public Payment addPayment(PaymentMethod method, BigDecimal amount, BigDecimal receivedAmount) {
        Payment payment = new Payment(this, method, amount, receivedAmount);
        payments.add(payment);
        return payment;
    }

    public void addStockWarnings(List<String> warnings) {
        stockWarnings.addAll(warnings);
    }

    public void markStockApplied() {
        this.stockApplied = true;
    }

    public void refreshPaymentState() {
        this.changeAmount = payments.stream().map(Payment::getChangeAmount).reduce(BigDecimal.ZERO, BigDecimal::add)
                .setScale(2, java.math.RoundingMode.HALF_UP);
        BigDecimal paid = confirmedOrPendingAmount();
        if (paid.compareTo(total) != 0) {
            throw new BusinessRuleException("A soma dos pagamentos deve ser igual ao total da venda.");
        }
        boolean pending = payments.stream().anyMatch(p -> p.getStatus() == PaymentStatus.PENDING);
        this.status = pending ? SaleStatus.AWAITING_PAYMENT : SaleStatus.COMPLETED;
    }

    public void cancel(Instant at, UUID by, String reason) {
        if (status == SaleStatus.CANCELLED) {
            throw new BusinessRuleException("A venda já está cancelada.");
        }
        this.status = SaleStatus.CANCELLED;
        this.cancelledAt = at;
        this.cancelledBy = by;
        this.cancelReason = reason;
        payments.forEach(Payment::cancel);
    }

    public boolean cancelled() {
        return status == SaleStatus.CANCELLED;
    }

    public boolean completed() {
        return status == SaleStatus.COMPLETED;
    }

    private BigDecimal confirmedOrPendingAmount() {
        return payments.stream()
                .filter(p -> p.getStatus() != PaymentStatus.CANCELLED)
                .map(Payment::getAmount)
                .reduce(BigDecimal.ZERO, BigDecimal::add)
                .setScale(2, java.math.RoundingMode.HALF_UP);
    }
}
