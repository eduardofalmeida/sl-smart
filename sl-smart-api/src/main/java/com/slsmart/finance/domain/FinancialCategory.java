package com.slsmart.finance.domain;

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
@Table(name = "financial_category")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class FinancialCategory extends AuditableEntity {

    @TenantId
    @Column(name = "tenant_id", nullable = false, updatable = false)
    private UUID tenantId;

    @Column(nullable = false)
    private String code;

    @Column(nullable = false)
    private String name;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private CategoryKind kind;

    @Column(nullable = false)
    private boolean active;

    public FinancialCategory(UUID tenantId, String code, String name, CategoryKind kind) {
        this.tenantId = tenantId;
        this.active = true;
        update(code, name, kind);
    }

    public void update(String code, String name, CategoryKind kind) {
        this.code = code;
        this.name = name;
        this.kind = kind;
    }

    public void activate() {
        this.active = true;
    }

    public void deactivate() {
        this.active = false;
    }
}
