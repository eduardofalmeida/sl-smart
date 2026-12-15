package com.slsmart.dining.domain;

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
import java.math.RoundingMode;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.TenantId;

@Entity
@Table(name = "tab")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Tab extends AuditableEntity {

    @TenantId
    @Column(name = "tenant_id", nullable = false, updatable = false)
    private UUID tenantId;

    @Column(name = "store_id", nullable = false, updatable = false)
    private UUID storeId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private TabType type;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private TabStatus status;

    @Column(nullable = false, updatable = false)
    private String number;

    @Column(name = "dining_table_id")
    private UUID diningTableId;

    @Column(name = "opened_by", updatable = false)
    private UUID openedBy;

    @Column(name = "guest_name")
    private String guestName;

    @Column(name = "card_code")
    private String cardCode;

    @Column(name = "qr_token")
    private String qrToken;

    @Column(nullable = false)
    private int covers;

    private String notes;

    @Column(name = "customer_document")
    private String customerDocument;

    @Column(name = "discount_amount", nullable = false)
    private BigDecimal discountAmount;

    @Column(name = "surcharge_amount", nullable = false)
    private BigDecimal surchargeAmount;

    @Column(name = "closed_at")
    private Instant closedAt;

    @Column(name = "closed_by")
    private UUID closedBy;

    @OneToMany(mappedBy = "tab", cascade = CascadeType.ALL)
    @OrderBy("sortOrder")
    private List<TabItem> items = new ArrayList<>();

    public Tab(UUID tenantId, UUID storeId, TabType type, String number, UUID diningTableId, UUID openedBy,
               String guestName, String cardCode, String qrToken, int covers, String notes) {
        this.tenantId = tenantId;
        this.storeId = storeId;
        this.type = type;
        this.status = TabStatus.OPEN;
        this.number = number;
        this.diningTableId = diningTableId;
        this.openedBy = openedBy;
        this.guestName = guestName;
        this.cardCode = cardCode;
        this.qrToken = qrToken;
        this.covers = covers;
        this.notes = notes;
        this.discountAmount = BigDecimal.ZERO.setScale(2);
        this.surchargeAmount = BigDecimal.ZERO.setScale(2);
    }

    public TabItem addItem(UUID variantId, UUID productId, String displayName, BigDecimal quantity,
                           BigDecimal unitPrice, String notes, boolean sendToKitchen) {
        ensureOpen();
        TabItem item = new TabItem(this, variantId, productId, displayName, quantity, unitPrice, notes, sendToKitchen,
                items.size());
        items.add(item);
        touch();
        return item;
    }

    public void applyTotals(BigDecimal discount, BigDecimal surcharge) {
        ensureCloseable();
        BigDecimal subtotal = subtotal();
        this.discountAmount = CashSession.money(discount == null ? BigDecimal.ZERO : discount);
        this.surchargeAmount = CashSession.money(surcharge == null ? BigDecimal.ZERO : surcharge);
        if (discountAmount.compareTo(subtotal) > 0) {
            throw new BusinessRuleException("O desconto não pode ser maior que o subtotal.");
        }
        touch();
    }

    public void requestCheck() {
        ensureOpen();
        if (billableItems().isEmpty()) {
            throw new BusinessRuleException("A comanda não possui itens para fechar.");
        }
        this.status = TabStatus.AWAITING_PAYMENT;
        touch();
    }

    public void reopenForService() {
        if (status != TabStatus.AWAITING_PAYMENT) {
            throw new BusinessRuleException("Somente comanda em pré-conta volta ao atendimento.");
        }
        this.status = TabStatus.OPEN;
        touch();
    }

    public void transferTo(UUID tableId) {
        ensureCloseable();
        if (type != TabType.TABLE && tableId == null) {
            return;
        }
        this.type = TabType.TABLE;
        this.diningTableId = tableId;
        touch();
    }

    public void close(Instant at, UUID by) {
        ensureCloseable();
        if (billableItems().isEmpty()) {
            this.status = TabStatus.CLOSED;
            this.closedAt = at;
            this.closedBy = by;
            touch();
            return;
        }
        throw new BusinessRuleException("Ainda há itens em aberto nesta comanda.");
    }

    public void markClosed(Instant at, UUID by) {
        this.status = TabStatus.CLOSED;
        this.closedAt = at;
        this.closedBy = by;
        touch();
    }

    public void cancel(Instant at, UUID by) {
        ensureCloseable();
        if (items.stream().anyMatch(TabItem::isBilled)) {
            throw new BusinessRuleException("Não é possível cancelar comanda com itens já faturados.");
        }
        items.stream().filter(item -> item.getStatus() != TabItemStatus.CANCELLED).forEach(TabItem::cancel);
        this.status = TabStatus.CANCELLED;
        this.closedAt = at;
        this.closedBy = by;
        touch();
    }

    public void setDocument(String document) {
        ensureCloseable();
        this.customerDocument = document;
        touch();
    }

    public void updateNotes(String notes, int covers, String guestName) {
        ensureCloseable();
        this.notes = notes;
        this.covers = covers;
        this.guestName = guestName;
        touch();
    }

    public BigDecimal subtotal() {
        return billableItems().stream().map(TabItem::getLineTotal).reduce(BigDecimal.ZERO, BigDecimal::add)
                .setScale(2, RoundingMode.HALF_UP);
    }

    public BigDecimal total() {
        return subtotal().subtract(discountAmount).add(surchargeAmount).setScale(2, RoundingMode.HALF_UP);
    }

    public List<TabItem> billableItems() {
        return items.stream().filter(TabItem::billable).toList();
    }

    public boolean isOpen() {
        return status == TabStatus.OPEN || status == TabStatus.AWAITING_PAYMENT;
    }

    public void ensureOpen() {
        if (status != TabStatus.OPEN) {
            throw new BusinessRuleException(status == TabStatus.AWAITING_PAYMENT
                    ? "A comanda está em pré-conta. Cancele a pré-conta para lançar itens."
                    : "A comanda não está aberta.");
        }
    }

    public void ensureCloseable() {
        if (!isOpen()) {
            throw new BusinessRuleException("A comanda não está aberta.");
        }
    }
}
