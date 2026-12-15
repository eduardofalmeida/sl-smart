package com.slsmart.offline.service;

import com.slsmart.sales.dto.SalePaymentRequest;
import com.slsmart.sales.dto.SaleRequest;
import com.slsmart.sales.dto.SaleResponse;
import com.slsmart.sales.service.PaymentMethodService;
import com.slsmart.sales.service.SaleService;
import com.slsmart.shared.exception.BusinessRuleException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class OfflineSyncService {

    private final SaleService sales;
    private final PaymentMethodService methods;

    public OfflineSyncService(SaleService sales, PaymentMethodService methods) {
        this.sales = sales;
        this.methods = methods;
    }

    @Transactional
    public SaleResponse syncSale(SaleRequest request, String idempotencyKey) {
        if (request.payments() == null || request.payments().isEmpty()) {
            throw new BusinessRuleException("A venda offline precisa ser paga no ato (dinheiro, vale ou crédito da loja).");
        }
        for (SalePaymentRequest payment : request.payments()) {
            methods.assertOfflineAllowed(payment.paymentMethodId());
        }
        return sales.create(request, idempotencyKey);
    }
}
