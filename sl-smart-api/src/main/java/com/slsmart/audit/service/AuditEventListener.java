package com.slsmart.audit.service;

import com.slsmart.shared.audit.AuditEvent;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

/** Persiste os {@link AuditEvent} publicados por qualquer módulo. */
@Component
public class AuditEventListener {

    private final AuditService auditService;

    public AuditEventListener(AuditService auditService) {
        this.auditService = auditService;
    }

    @EventListener
    public void on(AuditEvent event) {
        if (event.independent()) {
            auditService.recordIndependently(event);
        } else {
            auditService.record(event);
        }
    }
}
