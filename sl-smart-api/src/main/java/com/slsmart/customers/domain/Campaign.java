package com.slsmart.customers.domain;

import com.slsmart.shared.domain.AuditableEntity;
import com.slsmart.shared.exception.BusinessRuleException;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.TenantId;

@Entity
@Table(name = "campaign")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Campaign extends AuditableEntity {

    @TenantId
    @Column(name = "tenant_id", nullable = false, updatable = false)
    private UUID tenantId;

    @Column(nullable = false)
    private String title;

    @Column(nullable = false)
    private String body;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private CampaignStatus status;

    @Column(name = "sent_at")
    private Instant sentAt;

    @Column(name = "recipient_count", nullable = false)
    private int recipientCount;

    public Campaign(UUID tenantId, String title, String body) {
        this.tenantId = tenantId;
        this.title = title;
        this.body = body;
        this.status = CampaignStatus.DRAFT;
        this.recipientCount = 0;
    }

    public void markSent(int recipients, Instant at) {
        if (status != CampaignStatus.DRAFT) {
            throw new BusinessRuleException("A campanha já foi enviada.");
        }
        this.status = CampaignStatus.SENT;
        this.recipientCount = recipients;
        this.sentAt = at;
    }
}
