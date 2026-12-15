package com.slsmart.shared.audit;

import java.util.Objects;
import java.util.UUID;

/**
 * Fato auditável publicado via {@code ApplicationEventPublisher}. Tenant, loja, ator, requestId e IP
 * são completados a partir do contexto da requisição quando não informados.
 *
 * @param independent quando {@code true}, o registro é gravado em transação própria e persiste mesmo
 *                    que a operação em andamento falhe (tentativas negadas, falhas de login)
 */
public record AuditEvent(
        String action,
        String entityType,
        String entityId,
        Object oldValue,
        Object newValue,
        String reason,
        UUID tenantId,
        AuditActor actor,
        boolean independent) {

    public AuditEvent {
        Objects.requireNonNull(action, "action");
    }

    public static Builder of(String action) {
        return new Builder(action);
    }

    /** Ator explícito, para eventos sem principal autenticado (ex.: login). */
    public record AuditActor(String type, UUID id, String email) {
    }

    public static final class Builder {
        private final String action;
        private String entityType;
        private String entityId;
        private Object oldValue;
        private Object newValue;
        private String reason;
        private UUID tenantId;
        private AuditActor actor;
        private boolean independent;

        private Builder(String action) {
            this.action = action;
        }

        public Builder entity(String type, Object id) {
            this.entityType = type;
            this.entityId = id == null ? null : id.toString();
            return this;
        }

        public Builder change(Object oldValue, Object newValue) {
            this.oldValue = oldValue;
            this.newValue = newValue;
            return this;
        }

        public Builder reason(String reason) {
            this.reason = reason;
            return this;
        }

        public Builder tenant(UUID tenantId) {
            this.tenantId = tenantId;
            return this;
        }

        public Builder actor(String type, UUID id, String email) {
            this.actor = new AuditActor(type, id, email);
            return this;
        }

        public Builder independent() {
            this.independent = true;
            return this;
        }

        public AuditEvent build() {
            return new AuditEvent(action, entityType, entityId, oldValue, newValue, reason, tenantId, actor,
                    independent);
        }
    }
}
