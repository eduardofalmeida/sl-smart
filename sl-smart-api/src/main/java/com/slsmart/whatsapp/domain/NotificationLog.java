package com.slsmart.whatsapp.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.TenantId;

@Entity
@Table(name = "notification_log")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class NotificationLog {

    @Id
    private UUID id;

    @TenantId
    @Column(name = "tenant_id", nullable = false, updatable = false)
    private UUID tenantId;

    @Column(name = "store_id", nullable = false, updatable = false)
    private UUID storeId;

    @Column(name = "order_id")
    private UUID orderId;

    @Column(nullable = false)
    private String channel;

    @Column(name = "template_code", nullable = false)
    private String templateCode;

    @Column(nullable = false)
    private String destination;

    @Column(nullable = false)
    private String body;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private NotificationStatus status;

    @Column(nullable = false)
    private int attempts;

    @Column(name = "next_retry_at")
    private Instant nextRetryAt;

    @Column(name = "last_error")
    private String lastError;

    private String provider;

    @Column(name = "fallback_url")
    private String fallbackUrl;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    public NotificationLog(UUID tenantId, UUID storeId, UUID orderId, String templateCode, String destination,
                           String body, Instant now) {
        this.id = UUID.randomUUID();
        this.tenantId = tenantId;
        this.storeId = storeId;
        this.orderId = orderId;
        this.channel = "WHATSAPP";
        this.templateCode = templateCode;
        this.destination = destination;
        this.body = body;
        this.status = NotificationStatus.PENDING;
        this.attempts = 0;
        this.nextRetryAt = now;
        this.createdAt = now;
        this.updatedAt = now;
    }

    public void markSent(String provider, Instant now) {
        this.status = NotificationStatus.SENT;
        this.provider = provider;
        this.attempts += 1;
        this.nextRetryAt = null;
        this.lastError = null;
        this.updatedAt = now;
    }

    public void markFallback(String provider, String url, String error, Instant now) {
        this.status = NotificationStatus.FALLBACK;
        this.provider = provider;
        this.fallbackUrl = url;
        this.lastError = truncate(error);
        this.attempts += 1;
        this.nextRetryAt = null;
        this.updatedAt = now;
    }

    public void markFailed(String error, Instant nextRetry, Instant now) {
        this.status = nextRetry == null ? NotificationStatus.FAILED : NotificationStatus.PENDING;
        this.lastError = truncate(error);
        this.attempts += 1;
        this.nextRetryAt = nextRetry;
        this.updatedAt = now;
    }

    private static String truncate(String value) {
        if (value == null) {
            return null;
        }
        return value.length() > 500 ? value.substring(0, 500) : value;
    }
}
