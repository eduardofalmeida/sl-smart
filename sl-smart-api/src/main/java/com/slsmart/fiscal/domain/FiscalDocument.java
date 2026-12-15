package com.slsmart.fiscal.domain;

import com.slsmart.shared.domain.AuditableEntity;
import com.slsmart.shared.exception.BusinessRuleException;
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
@Table(name = "fiscal_document")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class FiscalDocument extends AuditableEntity {

    @TenantId
    @Column(name = "tenant_id", nullable = false, updatable = false)
    private UUID tenantId;

    @Column(name = "store_id", nullable = false, updatable = false)
    private UUID storeId;

    @Column(name = "sale_id", updatable = false)
    private UUID saleId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, updatable = false)
    private FiscalKind kind;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private FiscalStatus status;

    @Column(nullable = false)
    private int number;

    @Column(nullable = false)
    private int series;

    @Column(name = "access_key")
    private String accessKey;

    private String protocol;

    @Column(columnDefinition = "text")
    private String xml;

    @Column(columnDefinition = "bytea")
    private byte[] pdf;

    @Column(nullable = false)
    private boolean mock;

    @Column(name = "cancel_reason")
    private String cancelReason;

    public FiscalDocument(UUID tenantId, UUID storeId, UUID saleId, FiscalKind kind, FiscalStatus status, int number,
                          int series, String accessKey, String protocol, String xml, byte[] pdf, boolean mock) {
        this.tenantId = tenantId;
        this.storeId = storeId;
        this.saleId = saleId;
        this.kind = kind;
        this.status = status;
        this.number = number;
        this.series = series;
        this.accessKey = accessKey;
        this.protocol = protocol;
        this.xml = xml;
        this.pdf = pdf;
        this.mock = mock;
    }

    public void cancel(String reason) {
        if (status != FiscalStatus.ISSUED) {
            throw new BusinessRuleException("Só é possível cancelar um documento emitido.");
        }
        this.status = FiscalStatus.CANCELLED;
        this.cancelReason = reason;
    }

    public boolean valid() {
        return !mock && status == FiscalStatus.ISSUED;
    }
}
