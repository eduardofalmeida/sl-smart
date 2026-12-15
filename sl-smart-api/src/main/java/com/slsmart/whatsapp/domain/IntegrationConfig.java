package com.slsmart.whatsapp.domain;

import com.slsmart.shared.domain.AuditableEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;
import java.util.UUID;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.TenantId;

@Entity
@Table(name = "integration_config")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class IntegrationConfig extends AuditableEntity {

    @TenantId
    @Column(name = "tenant_id", nullable = false, updatable = false)
    private UUID tenantId;

    @Column(name = "store_id", nullable = false, updatable = false)
    private UUID storeId;

    @Column(nullable = false)
    private String kind;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private WhatsAppProvider provider;

    @Column(nullable = false)
    private boolean enabled;

    private String extra;

    public IntegrationConfig(UUID tenantId, UUID storeId) {
        this.tenantId = tenantId;
        this.storeId = storeId;
        this.kind = "WHATSAPP";
        this.provider = WhatsAppProvider.NONE;
        this.enabled = false;
    }

    public void update(WhatsAppProvider provider, boolean enabled, String extra) {
        this.provider = provider == null ? WhatsAppProvider.NONE : provider;
        this.enabled = enabled;
        this.extra = extra;
        touch();
    }
}
