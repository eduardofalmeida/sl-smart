package com.slsmart.sales.payments;

import com.slsmart.sales.domain.Payment;
import com.slsmart.sales.domain.PaymentStatus;
import com.slsmart.sales.repository.PaymentRepository;
import com.slsmart.sales.service.SaleService;
import com.slsmart.shared.exception.BusinessRuleException;
import com.slsmart.shared.exception.ResourceNotFoundException;
import com.slsmart.shared.tenant.StoreContext;
import com.slsmart.shared.tenant.TenantContext;
import com.slsmart.shared.validation.Normalizers;
import com.slsmart.tenant.service.WebhookAuthenticator;
import com.slsmart.tenant.service.WebhookAuthenticator.Kind;
import java.util.UUID;
import org.springframework.stereotype.Service;

@Service
public class PaymentWebhookService {

    private final PaymentRepository payments;
    private final SaleService sales;
    private final WebhookAuthenticator authenticator;

    public PaymentWebhookService(PaymentRepository payments, SaleService sales, WebhookAuthenticator authenticator) {
        this.payments = payments;
        this.sales = sales;
        this.authenticator = authenticator;
    }

    public PaymentWebhookAck confirmStub(UUID tenantId, String secret, String externalRef) {
        authenticator.require(tenantId, secret, Kind.PAYMENT);
        String ref = Normalizers.text(externalRef);
        if (ref == null) {
            throw new BusinessRuleException("Informe a referência externa do pagamento.");
        }
        return TenantContext.callInTenant(tenantId, () -> confirm(tenantId, ref));
    }

    private PaymentWebhookAck confirm(UUID tenantId, String ref) {
        Payment payment = payments.findByTenantIdAndExternalRef(tenantId, ref)
                .orElseThrow(() -> new ResourceNotFoundException("Pagamento"));
        StoreContext.set(payment.getSale().getStoreId());
        try {
            sales.confirmPaymentFromWebhook(payment.getId());
            return new PaymentWebhookAck(payment.getId(), payment.getExternalRef(), PaymentStatus.CONFIRMED.name());
        } finally {
            StoreContext.clear();
        }
    }
}
