package com.slsmart.offline.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.slsmart.sales.dto.SaleItemRequest;
import com.slsmart.sales.dto.SalePaymentRequest;
import com.slsmart.sales.dto.SaleRequest;
import com.slsmart.sales.dto.SaleResponse;
import com.slsmart.sales.service.PaymentMethodService;
import com.slsmart.sales.service.SaleService;
import com.slsmart.shared.exception.BusinessRuleException;
import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class OfflineSyncServiceTest {

    @Mock private SaleService sales;
    @Mock private PaymentMethodService methods;
    private OfflineSyncService service;

    @BeforeEach
    void setUp() {
        service = new OfflineSyncService(sales, methods);
    }

    @Test
    void rejectsEmptyPaymentsAndDelegatesCashSale() {
        SaleRequest empty = request(List.of());
        assertThatThrownBy(() -> service.syncSale(empty, "offline-1")).isInstanceOf(BusinessRuleException.class);

        UUID cash = UUID.randomUUID();
        SaleRequest paid = request(List.of(new SalePaymentRequest(cash, new BigDecimal("10.00"), new BigDecimal("10.00"))));
        when(sales.create(eq(paid), eq("offline-1"))).thenReturn(org.mockito.Mockito.mock(SaleResponse.class));
        assertThat(service.syncSale(paid, "offline-1")).isNotNull();
        verify(methods).assertOfflineAllowed(cash);

        doThrow(new BusinessRuleException("pix")).when(methods).assertOfflineAllowed(any());
        assertThatThrownBy(() -> service.syncSale(paid, "offline-2")).isInstanceOf(BusinessRuleException.class);
    }

    private static SaleRequest request(List<SalePaymentRequest> payments) {
        return new SaleRequest(List.of(new SaleItemRequest(UUID.randomUUID(), BigDecimal.ONE, null, List.of())),
                BigDecimal.ZERO, BigDecimal.ZERO, null, null, null, payments, null);
    }
}
