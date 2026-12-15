package com.slsmart.sales.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;

import com.slsmart.sales.repository.PaymentRepository;
import com.slsmart.sales.repository.SaleRepository;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class SalesCustomerQueryTest {

    @Mock
    private SaleRepository sales;
    @Mock
    private PaymentRepository payments;
    @InjectMocks
    private SalesCustomerQuery query;

    @Test
    void statsAndTotals() {
        UUID customerId = UUID.randomUUID();
        when(sales.purchaseStats(customerId)).thenReturn(List.of());
        assertThat(query.stats(customerId).count()).isZero();

        Instant last = Instant.parse("2026-10-30T15:00:00Z");
        when(sales.purchaseStats(customerId)).thenReturn(List.<Object[]>of(new Object[] {2L, new BigDecimal("40.00"), last}));
        assertThat(query.stats(customerId).total()).isEqualByComparingTo("40.00");
        assertThat(query.stats(customerId).lastPurchaseAt()).isEqualTo(last);

        UUID tenantId = UUID.randomUUID();
        when(sales.completedTotal(tenantId, null, last, last.plusSeconds(1))).thenReturn(null);
        assertThat(query.completedTotal(tenantId, null, last, last.plusSeconds(1))).isEqualByComparingTo("0.00");
        when(payments.confirmedInflows(tenantId, null, last, last.plusSeconds(1))).thenReturn(new BigDecimal("9.00"));
        assertThat(query.confirmedInflows(tenantId, null, last, last.plusSeconds(1))).isEqualByComparingTo("9.00");
    }
}
