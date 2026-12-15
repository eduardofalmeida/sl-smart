package com.slsmart.whatsapp.service;

import com.slsmart.shared.privacy.PersonalDataErasure;
import com.slsmart.shared.tenant.TenantContext;
import com.slsmart.whatsapp.repository.NotificationLogRepository;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

@Component
public class NotificationErasureListener {

    private final NotificationLogRepository logs;

    public NotificationErasureListener(NotificationLogRepository logs) {
        this.logs = logs;
    }

    @TransactionalEventListener(phase = TransactionPhase.BEFORE_COMMIT)
    public void erase(PersonalDataErasure event) {
        var tenantId = TenantContext.requireTenantId();
        for (String token : event.tokens()) {
            if (token != null && token.length() >= 8) {
                logs.redactPersonalData(tenantId, token);
            }
        }
    }
}
