package com.slsmart.audit;

import com.slsmart.shared.audit.AuditActions;
import java.util.Set;

/**
 * Recortes da auditoria visíveis na administração da plataforma. Venda, cliente, estoque e cozinha
 * ficam de fora. Os valores são os persistidos em {@link AuditActions}.
 */
public final class PlatformAuditCatalog {

    /** Fatos administrativos de uma empresa, na ficha dela. */
    public static final Set<String> COMPANY_FILE = Set.of(
            AuditActions.TENANT_CREATED,
            AuditActions.TENANT_UPDATED,
            AuditActions.TENANT_SUSPENDED,
            AuditActions.TENANT_REACTIVATED,
            AuditActions.STORE_CREATED,
            AuditActions.STORE_UPDATED,
            AuditActions.STORE_ACTIVATED,
            AuditActions.STORE_DEACTIVATED,
            AuditActions.USER_CREATED,
            AuditActions.USER_UPDATED,
            AuditActions.USER_ACTIVATED,
            AuditActions.USER_DEACTIVATED,
            AuditActions.PASSWORD_RESET,
            AuditActions.SUBSCRIPTION_STARTED,
            AuditActions.SUBSCRIPTION_CHANGED,
            AuditActions.SUBSCRIPTION_PAYMENT);

    /**
     * Fatos da plataforma. Uma edição feita pelo proprietário da empresa não entra aqui: ela só aparece
     * quando o ator é o administrador da plataforma.
     */
    public static final Set<String> PLATFORM = Set.of(
            AuditActions.PLATFORM_ADMIN_BOOTSTRAPPED,
            AuditActions.PLATFORM_ADMIN_CREATED,
            AuditActions.PLATFORM_ADMIN_ACTIVATED,
            AuditActions.PLATFORM_ADMIN_DEACTIVATED,
            AuditActions.TENANT_CREATED,
            AuditActions.TENANT_SUSPENDED,
            AuditActions.TENANT_REACTIVATED,
            AuditActions.PLAN_CREATED,
            AuditActions.PLAN_UPDATED,
            AuditActions.SUBSCRIPTION_STARTED,
            AuditActions.SUBSCRIPTION_CHANGED,
            AuditActions.SUBSCRIPTION_PAYMENT);

    private PlatformAuditCatalog() {
    }
}
