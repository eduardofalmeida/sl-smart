package com.slsmart.whatsapp.domain;

import com.slsmart.shared.domain.AuditableEntity;
import com.slsmart.shared.validation.Normalizers;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import java.util.UUID;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.TenantId;

@Entity
@Table(name = "whatsapp_template")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class WhatsAppTemplate extends AuditableEntity {

    @TenantId
    @Column(name = "tenant_id", nullable = false, updatable = false)
    private UUID tenantId;

    @Column(name = "store_id", nullable = false, updatable = false)
    private UUID storeId;

    @Column(nullable = false)
    private String code;

    @Column(nullable = false)
    private String name;

    @Column(nullable = false)
    private String body;

    @Column(nullable = false)
    private boolean active;

    public WhatsAppTemplate(UUID tenantId, UUID storeId, String code, String name, String body) {
        this.tenantId = tenantId;
        this.storeId = storeId;
        this.code = code;
        this.name = name;
        this.body = body;
        this.active = true;
    }

    public void update(String name, String body, boolean active) {
        this.name = Normalizers.text(name);
        this.body = Normalizers.text(body);
        this.active = active;
        touch();
    }
}
