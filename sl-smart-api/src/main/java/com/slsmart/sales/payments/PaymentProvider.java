package com.slsmart.sales.payments;

import com.slsmart.sales.domain.Payment;

/**
 * Adaptador de PSP de venda (PIX/cartão). Independente de {@code BillingGateway} (assinatura SaaS).
 * Implementações reais entram quando houver credenciais; o stub só gera referência local.
 */
public interface PaymentProvider {

    String name();

    /** Registra cobrança externa para pagamentos pendentes; não confirma pagamento. */
    ChargeRef registerCharge(Payment payment);

    record ChargeRef(String provider, String externalRef) {
    }
}
