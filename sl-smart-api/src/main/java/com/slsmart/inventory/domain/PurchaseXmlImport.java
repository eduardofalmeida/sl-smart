package com.slsmart.inventory.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EntityListeners;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.TenantId;
import org.springframework.data.annotation.CreatedBy;
import org.springframework.data.annotation.CreatedDate;
import org.springframework.data.jpa.domain.support.AuditingEntityListener;

@Entity
@Table(name = "purchase_xml_import")
@EntityListeners(AuditingEntityListener.class)
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class PurchaseXmlImport {

    @Id
    private UUID id;

    @TenantId
    @Column(name = "tenant_id", nullable = false, updatable = false)
    private UUID tenantId;

    @Column(name = "store_id", nullable = false, updatable = false)
    private UUID storeId;

    @Column(name = "access_key", nullable = false, updatable = false)
    private String accessKey;

    @Column(name = "supplier_document")
    private String supplierDocument;

    @Column(name = "supplier_name")
    private String supplierName;

    @Column(name = "xml_sha256", nullable = false, updatable = false)
    private String xmlSha256;

    @Column(name = "purchase_order_id")
    private UUID purchaseOrderId;

    @CreatedDate
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @CreatedBy
    @Column(name = "created_by", updatable = false)
    private UUID createdBy;

    public PurchaseXmlImport(UUID tenantId, UUID storeId, String accessKey, String supplierDocument,
                             String supplierName, String xmlSha256) {
        this.id = UUID.randomUUID();
        this.tenantId = tenantId;
        this.storeId = storeId;
        this.accessKey = accessKey;
        this.supplierDocument = supplierDocument;
        this.supplierName = supplierName;
        this.xmlSha256 = xmlSha256;
    }

    public void linkOrder(UUID purchaseOrderId) {
        this.purchaseOrderId = purchaseOrderId;
    }
}
