package com.slsmart.whatsapp.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.TenantId;

/** Um envio do resumo do dia (D-128). Só leitura pela aplicação: as linhas entram por SQL idempotente. */
@Entity
@Table(name = "daily_summary_dispatch")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class DailySummaryDispatch {

    @Id
    private UUID id;

    @TenantId
    @Column(name = "tenant_id", nullable = false, updatable = false)
    private UUID tenantId;

    @Column(name = "store_id", nullable = false)
    private UUID storeId;

    @Column(name = "business_date", nullable = false)
    private LocalDate businessDate;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private DailySummaryModel model;

    @Column(name = "recipient_id")
    private UUID recipientId;

    @Column(nullable = false)
    private String destination;

    @Column(name = "trigger_kind", nullable = false)
    private String triggerKind;

    @Column(name = "notification_id")
    private UUID notificationId;

    @Column(name = "created_by")
    private UUID createdBy;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;
}
