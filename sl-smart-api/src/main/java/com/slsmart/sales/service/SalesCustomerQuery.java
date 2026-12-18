package com.slsmart.sales.service;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.slsmart.sales.repository.PaymentRepository;
import com.slsmart.sales.repository.SaleRepository;

@Service
public class SalesCustomerQuery {

    public record PurchaseStats(long count, BigDecimal total, Instant lastPurchaseAt) {
    }

    public record InflowLine(Instant occurredAt, String kind, BigDecimal amount, String saleNumber) {
    }

    private final SaleRepository sales;
    private final PaymentRepository payments;

    public SalesCustomerQuery(SaleRepository sales, PaymentRepository payments) {
        this.sales = sales;
        this.payments = payments;
    }

    @Transactional(readOnly = true)
    public PurchaseStats stats(UUID customerId) {
        List<Object[]> rows = sales.purchaseStats(customerId);
        if (rows.isEmpty() || rows.getFirst()[0] == null) {
            return new PurchaseStats(0, BigDecimal.ZERO.setScale(2), null);
        }
        Object[] row = rows.getFirst();
        return new PurchaseStats(((Number) row[0]).longValue(), (BigDecimal) row[1], (Instant) row[2]);
    }

    @Transactional(readOnly = true)
    public BigDecimal completedTotal(UUID tenantId, UUID storeId, Instant from, Instant to) {
        BigDecimal total = sales.completedTotal(tenantId, storeId, from, to);
        return total == null ? BigDecimal.ZERO.setScale(2) : total;
    }

    @Transactional(readOnly = true)
    public BigDecimal completedServiceFees(UUID tenantId, UUID storeId, Instant from, Instant to) {
        BigDecimal total = sales.completedServiceFees(tenantId, storeId, from, to);
        return total == null ? BigDecimal.ZERO.setScale(2) : total;
    }

    @Transactional(readOnly = true)
    public BigDecimal confirmedInflows(UUID tenantId, UUID storeId, Instant from, Instant to) {
        BigDecimal total = payments.confirmedInflows(tenantId, storeId, from, to);
        return total == null ? BigDecimal.ZERO.setScale(2) : total;
    }

    @Transactional(readOnly = true)
    public List<InflowLine> confirmedInflowLines(UUID tenantId, UUID storeId, Instant from, Instant to, int limit) {
        return payments.listConfirmedInflows(tenantId, storeId, from, to, PageRequest.of(0, limit)).stream()
                .map(row -> new InflowLine((Instant) row[0], String.valueOf(row[1]), (BigDecimal) row[2],
                        row[3] == null ? "" : String.valueOf(row[3])))
                .toList();
    }
}
