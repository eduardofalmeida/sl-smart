package com.slsmart.shared.tenant;

import com.slsmart.shared.audit.AuditActions;
import com.slsmart.shared.audit.AuditEvent;
import com.slsmart.shared.exception.ResourceNotFoundException;
import java.util.UUID;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

/**
 * Trata a ausência de um registro no tenant corrente. Se o registro existir em outro tenant, a tentativa
 * é auditada; em ambos os casos o cliente recebe 404, sem revelar a existência do registro.
 */
@Component
public class CrossTenantGuard {

    private final JdbcTemplate jdbcTemplate;
    private final ApplicationEventPublisher events;

    public CrossTenantGuard(JdbcTemplate jdbcTemplate, ApplicationEventPublisher events) {
        this.jdbcTemplate = jdbcTemplate;
        this.events = events;
    }

    /**
     * @param entityType tipo reconhecido pela função {@code app_record_tenant} (ex.: {@code USER}, {@code STORE})
     */
    public ResourceNotFoundException notFound(String entityType, UUID id, String resourceName) {
        UUID owner = jdbcTemplate.queryForObject("select app_record_tenant(?, ?)", UUID.class, entityType, id);
        UUID current = TenantContext.currentTenantId().orElse(null);
        if (owner != null && !owner.equals(current)) {
            events.publishEvent(AuditEvent.of(AuditActions.CROSS_TENANT_ACCESS)
                    .entity(entityType, id)
                    .independent()
                    .build());
        }
        return new ResourceNotFoundException(resourceName);
    }
}
