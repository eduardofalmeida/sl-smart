package com.slsmart.whatsapp.service;

import com.slsmart.shared.exception.BusinessRuleException;
import com.slsmart.shared.tenant.CrossTenantGuard;
import com.slsmart.shared.tenant.StoreContext;
import com.slsmart.shared.tenant.TenantContext;
import com.slsmart.whatsapp.domain.IntegrationConfig;
import com.slsmart.whatsapp.domain.NotificationLog;
import com.slsmart.whatsapp.domain.NotificationStatus;
import com.slsmart.whatsapp.dto.WhatsAppDtos;
import com.slsmart.whatsapp.repository.NotificationLogRepository;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.domain.PageRequest;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

@Service
public class NotificationService {

    private static final Logger log = LoggerFactory.getLogger(NotificationService.class);

    private final NotificationLogRepository logs;
    private final NotificationDispatchService dispatch;
    private final CrossTenantGuard crossTenantGuard;
    private final Clock clock;

    public NotificationService(NotificationLogRepository logs, NotificationDispatchService dispatch,
                               CrossTenantGuard crossTenantGuard, Clock clock) {
        this.logs = logs;
        this.dispatch = dispatch;
        this.crossTenantGuard = crossTenantGuard;
        this.clock = clock;
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void onNotify(DeliveryNotifyEvent event) {
        try {
            TenantContext.callInTenant(event.tenantId(), () -> {
                StoreContext.set(event.storeId());
                try {
                    dispatch.enqueueAndSend(event);
                    return null;
                } finally {
                    StoreContext.clear();
                }
            });
        } catch (RuntimeException ex) {
            log.warn("WhatsApp não enviou (pedido segue): {}", ex.getMessage());
        }
    }

    @Transactional(readOnly = true)
    public List<WhatsAppDtos.LogRow> listLogs(NotificationStatus status) {
        UUID storeId = StoreContext.requireStoreId();
        var page = PageRequest.of(0, 50);
        var result = status == null
                ? logs.findByStoreIdOrderByCreatedAtDesc(storeId, page)
                : logs.findByStoreIdAndStatusOrderByCreatedAtDesc(storeId, status, page);
        return result.map(WhatsAppDtos.LogRow::of).getContent();
    }

    @Transactional(readOnly = true)
    public WhatsAppDtos.QueueSummary queueSummary() {
        UUID storeId = StoreContext.requireStoreId();
        Instant since = clock.instant().minus(Duration.ofHours(24));
        return new WhatsAppDtos.QueueSummary(
                logs.countByStoreIdAndStatus(storeId, NotificationStatus.PENDING),
                logs.countByStoreIdAndStatus(storeId, NotificationStatus.FAILED),
                logs.countByStoreIdAndStatus(storeId, NotificationStatus.FALLBACK),
                logs.countByStoreIdAndStatusSince(storeId, NotificationStatus.SENT, since));
    }

    @Transactional
    public WhatsAppDtos.LogRow retryLog(UUID id) {
        NotificationLog row = logs.findByIdAndStoreId(id, StoreContext.requireStoreId())
                .orElseThrow(() -> crossTenantGuard.notFound("NOTIFICATION_LOG", id, "Mensagem WhatsApp"));
        if (row.getStatus() == NotificationStatus.SENT) {
            throw new BusinessRuleException("Esta mensagem já foi enviada.");
        }
        dispatch.retryNow(row);
        return WhatsAppDtos.LogRow.of(row);
    }

    @Transactional
    public WhatsAppDtos.Integration getIntegration() {
        IntegrationConfig row = dispatch.requireIntegration();
        return WhatsAppDtos.Integration.of(row, dispatch.credentialsConfigured(row.getProvider()));
    }

    @Transactional
    public WhatsAppDtos.Integration updateIntegration(WhatsAppDtos.IntegrationUpdate request) {
        IntegrationConfig row = dispatch.requireIntegration();
        com.slsmart.shared.domain.Versions.ensure(row, request.version());
        row.update(request.provider(), request.enabled(), request.extra());
        IntegrationConfig saved = dispatch.saveIntegration(row);
        return WhatsAppDtos.Integration.of(saved, dispatch.credentialsConfigured(saved.getProvider()));
    }

    @Scheduled(fixedDelay = 60_000)
    public void retryPending() {
        TenantContext.runAsSystem(() -> {
            Instant now = clock.instant();
            for (NotificationLog row : logs.findByStatusAndNextRetryAtLessThanEqual(NotificationStatus.PENDING, now)) {
                try {
                    TenantContext.callInTenant(row.getTenantId(), () -> {
                        StoreContext.set(row.getStoreId());
                        try {
                            dispatch.attempt(row);
                            return null;
                        } finally {
                            StoreContext.clear();
                        }
                    });
                } catch (RuntimeException ex) {
                    log.warn("Retry WhatsApp falhou: {}", ex.getMessage());
                }
            }
        });
    }
}
