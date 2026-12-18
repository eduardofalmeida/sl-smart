package com.slsmart.whatsapp.domain;

import com.slsmart.shared.domain.BaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.EnumSet;
import java.util.Set;
import java.util.UUID;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.TenantId;

/**
 * Quem recebe o resumo do fechamento do dia de uma loja (D-128). O consentimento é declarado por quem cadastra
 * e renovado a cada troca de telefone.
 */
@Entity
@Table(name = "daily_summary_recipient")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class DailySummaryRecipient extends BaseEntity {

    @TenantId
    @Column(name = "tenant_id", nullable = false, updatable = false)
    private UUID tenantId;

    @Column(name = "store_id", nullable = false, updatable = false)
    private UUID storeId;

    @Column(nullable = false, length = 120)
    private String name;

    @Column(nullable = false, length = 20)
    private String phone;

    @Column(nullable = false)
    private boolean financial;

    @Column(nullable = false)
    private boolean stock;

    @Column(nullable = false)
    private boolean operations;

    @Column(nullable = false)
    private boolean active;

    @Column(name = "consent_at", nullable = false)
    private Instant consentAt;

    @Column(name = "consent_by", nullable = false)
    private UUID consentBy;

    public DailySummaryRecipient(UUID tenantId, UUID storeId, String phone, Instant consentAt, UUID consentBy) {
        this.tenantId = tenantId;
        this.storeId = storeId;
        this.phone = phone;
        this.active = true;
        this.consentAt = consentAt;
        this.consentBy = consentBy;
    }

    public void update(String name, Set<DailySummaryModel> models, boolean active) {
        this.name = name;
        this.financial = models.contains(DailySummaryModel.FINANCIAL);
        this.stock = models.contains(DailySummaryModel.STOCK);
        this.operations = models.contains(DailySummaryModel.OPERATIONS);
        this.active = active;
    }

    /** Telefone novo exige consentimento novo. */
    public void changePhone(String phone, Instant consentAt, UUID consentBy) {
        this.phone = phone;
        this.consentAt = consentAt;
        this.consentBy = consentBy;
    }

    public Set<DailySummaryModel> models() {
        Set<DailySummaryModel> models = EnumSet.noneOf(DailySummaryModel.class);
        if (financial) {
            models.add(DailySummaryModel.FINANCIAL);
        }
        if (stock) {
            models.add(DailySummaryModel.STOCK);
        }
        if (operations) {
            models.add(DailySummaryModel.OPERATIONS);
        }
        return models;
    }
}
