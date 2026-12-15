package com.slsmart.sales.service;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.when;

import com.slsmart.cash.service.CashSessionService;
import com.slsmart.catalog.service.CatalogPosQuery;
import com.slsmart.inventory.service.StockLedger;
import com.slsmart.sales.dto.SaleItemRequest;
import com.slsmart.sales.dto.SaleRequest;
import com.slsmart.sales.dto.SaleResponse;
import com.slsmart.sales.repository.PaymentRepository;
import com.slsmart.sales.repository.PaymentTransactionRepository;
import com.slsmart.sales.repository.SaleRepository;
import com.slsmart.shared.exception.ApiException;
import com.slsmart.shared.exception.BusinessRuleException;
import com.slsmart.shared.tenant.StoreContext;
import com.slsmart.shared.tenant.TenantContext;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;

@ExtendWith(MockitoExtension.class)
class SaleServiceTest {

    @Mock
    private SaleRepository sales;
    @Mock
    private PaymentRepository payments;
    @Mock
    private PaymentTransactionRepository transactions;
    @Mock
    private PaymentMethodService paymentMethods;
    @Mock
    private CashSessionService cashSessions;
    @Mock
    private CatalogPosQuery catalog;
    @Mock
    private StockLedger ledger;
    @Mock
    private PosOperatorService operators;
    @Mock
    private IdempotencyService idempotency;
    @Mock
    private com.slsmart.customers.service.CustomerService customers;
    @Mock
    private com.slsmart.finance.service.CustomerFinanceService finance;
    @Mock
    private com.slsmart.sales.payments.PaymentProvider paymentProvider;
    @Mock
    private com.slsmart.shared.tenant.CrossTenantGuard crossTenantGuard;
    @Mock
    private ApplicationEventPublisher events;

    private SaleService service;

    @BeforeEach
    void setUp() {
        service = new SaleService(sales, payments, transactions, paymentMethods, cashSessions, catalog, ledger,
                operators, idempotency, customers, finance, paymentProvider, crossTenantGuard, events,
                Clock.fixed(Instant.parse("2026-10-30T15:00:00Z"), ZoneOffset.UTC));
        TenantContext.enterTenant(UUID.randomUUID());
        StoreContext.set(UUID.randomUUID());
    }

    @AfterEach
    void tearDown() {
        TenantContext.clear();
        StoreContext.clear();
    }

    @Test
    void createRequiresIdempotencyKeyAndOpenCash() {
        SaleRequest request = new SaleRequest(
                List.of(new SaleItemRequest(UUID.randomUUID(), BigDecimal.ONE, null, List.of())),
                null, null, null, null, null, null, null);
        when(idempotency.run(isNull(), eq(request), eq(SaleResponse.class), any(), any(), any()))
                .thenThrow(new ApiException(
                        com.slsmart.shared.exception.ErrorCode.VALIDATION_ERROR,
                        "Informe Idempotency-Key (8 a 64 caracteres)."));
        assertThatThrownBy(() -> service.create(request, null)).isInstanceOf(ApiException.class);

        when(idempotency.run(eq("sale-key-01"), eq(request), eq(SaleResponse.class), any(), any(), any()))
                .thenAnswer(invocation -> {
                    java.util.function.Supplier<?> action = invocation.getArgument(5);
                    return action.get();
                });
        when(cashSessions.requireOpenForSale()).thenThrow(new BusinessRuleException("Abra o caixa antes de vender."));
        assertThatThrownBy(() -> service.create(request, "sale-key-01")).isInstanceOf(BusinessRuleException.class);
    }
}
