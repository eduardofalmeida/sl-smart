package com.slsmart.delivery.service;

import com.slsmart.delivery.repository.DeliveryOrderRepository;
import com.slsmart.shared.privacy.PersonalDataErasure;
import com.slsmart.shared.tenant.TenantContext;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

@Component
public class DeliveryErasureListener {

    private final DeliveryOrderRepository orders;

    public DeliveryErasureListener(DeliveryOrderRepository orders) {
        this.orders = orders;
    }

    @TransactionalEventListener(phase = TransactionPhase.BEFORE_COMMIT)
    public void erase(PersonalDataErasure event) {
        var tenantId = TenantContext.requireTenantId();
        for (String token : event.tokens()) {
            if (token != null && token.length() >= 8) {
                orders.redactPersonalData(tenantId, token);
            }
        }
    }
}
