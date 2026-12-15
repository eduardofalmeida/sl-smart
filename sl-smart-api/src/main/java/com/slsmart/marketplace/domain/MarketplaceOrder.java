package com.slsmart.marketplace.domain;

import com.slsmart.shared.domain.AuditableEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import java.util.UUID;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.TenantId;

@Entity
@Table(name = "marketplace_order")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class MarketplaceOrder extends AuditableEntity {

    @TenantId
    @Column(name = "tenant_id", nullable = false, updatable = false)
    private UUID tenantId;

    @Column(name = "store_id", nullable = false, updatable = false)
    private UUID storeId;

    @Column(nullable = false, updatable = false)
    private String provider;

    @Column(name = "external_order_id", nullable = false, updatable = false)
    private String externalOrderId;

    @Column(name = "delivery_order_id")
    private UUID deliveryOrderId;

    @Column(name = "payload_summary")
    private String payloadSummary;

    @Column(nullable = false)
    private String status;

    public MarketplaceOrder(UUID tenantId, UUID storeId, String provider, String externalOrderId,
                            String payloadSummary) {
        this.tenantId = tenantId;
        this.storeId = storeId;
        this.provider = provider;
        this.externalOrderId = externalOrderId;
        this.payloadSummary = payloadSummary;
        this.status = "IMPORTED";
    }

    public void linkDelivery(UUID deliveryOrderId) {
        this.deliveryOrderId = deliveryOrderId;
        this.status = "IMPORTED";
    }

    public void markFailed(String summary) {
        this.status = "FAILED";
        this.payloadSummary = summary;
    }
}
