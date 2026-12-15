package com.slsmart.shared.tenant;

import java.util.Map;
import java.util.UUID;
import org.hibernate.cfg.AvailableSettings;
import org.hibernate.context.spi.CurrentTenantIdentifierResolver;
import org.springframework.boot.autoconfigure.orm.jpa.HibernatePropertiesCustomizer;
import org.springframework.stereotype.Component;

/**
 * Informa ao Hibernate o tenant corrente para entidades com {@code @TenantId}: filtra consultas e
 * preenche o tenant em inclusões. O modo sistema corresponde ao tenant "raiz" do Hibernate (sem filtro).
 */
@Component
public class TenantIdentifierResolver implements CurrentTenantIdentifierResolver<UUID>, HibernatePropertiesCustomizer {

    /** Identificador sentinela do modo sistema. */
    static final UUID ROOT = new UUID(0L, 0L);
    /** Identificador sentinela sem tenant: nenhum registro corresponde a ele. */
    static final UUID NONE = new UUID(0L, 1L);

    @Override
    public UUID resolveCurrentTenantIdentifier() {
        TenantContext.Scope scope = TenantContext.current();
        if (scope.system()) {
            return ROOT;
        }
        return scope.tenantId() == null ? NONE : scope.tenantId();
    }

    @Override
    public boolean validateExistingCurrentSessions() {
        return false;
    }

    @Override
    public boolean isRoot(UUID tenantId) {
        return ROOT.equals(tenantId);
    }

    @Override
    public void customize(Map<String, Object> hibernateProperties) {
        hibernateProperties.put(AvailableSettings.MULTI_TENANT_IDENTIFIER_RESOLVER, this);
    }
}
