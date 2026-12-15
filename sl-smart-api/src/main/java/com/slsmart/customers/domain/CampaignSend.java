package com.slsmart.customers.domain;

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
import org.springframework.data.annotation.CreatedDate;
import org.springframework.data.jpa.domain.support.AuditingEntityListener;

@Entity
@Table(name = "campaign_send")
@EntityListeners(AuditingEntityListener.class)
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class CampaignSend {

    @Id
    private UUID id;

    @TenantId
    @Column(name = "tenant_id", nullable = false, updatable = false)
    private UUID tenantId;

    @Column(name = "campaign_id", nullable = false, updatable = false)
    private UUID campaignId;

    @Column(name = "customer_id", nullable = false, updatable = false)
    private UUID customerId;

    @Column(nullable = false)
    private String channel;

    @Column(nullable = false)
    private String status;

    @Column(name = "notification_log_id")
    private UUID notificationLogId;

    @Column(name = "last_error")
    private String lastError;

    @CreatedDate
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    public CampaignSend(UUID tenantId, UUID campaignId, UUID customerId) {
        this.id = UUID.randomUUID();
        this.tenantId = tenantId;
        this.campaignId = campaignId;
        this.customerId = customerId;
        this.channel = "WHATSAPP";
        this.status = "QUEUED";
    }

    public void markSent(UUID notificationLogId) {
        this.status = "SENT";
        this.notificationLogId = notificationLogId;
        this.lastError = null;
    }

    public void markFailed(String error) {
        this.status = "FAILED";
        this.lastError = truncate(error);
    }

    public void markSkipped(String reason) {
        this.status = "SKIPPED";
        this.lastError = truncate(reason);
    }

    private static String truncate(String value) {
        if (value == null) {
            return null;
        }
        return value.length() > 500 ? value.substring(0, 500) : value;
    }
}
