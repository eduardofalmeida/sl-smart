package com.slsmart.billing.gateway;

/** Abstração de cobrança. A integração real com PSP é etapa independente. */
public interface BillingGateway {

    ChargeResult charge(ChargeRequest request);
}
