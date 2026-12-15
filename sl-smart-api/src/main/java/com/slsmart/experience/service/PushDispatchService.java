package com.slsmart.experience.service;

import com.slsmart.experience.domain.PushSubscription;
import com.slsmart.experience.repository.PushSubscriptionRepository;
import com.slsmart.shared.security.CurrentPrincipal;
import com.slsmart.shared.tenant.StoreContext;
import com.slsmart.shared.tenant.TenantContext;
import com.slsmart.shared.validation.Normalizers;
import com.slsmart.whatsapp.service.DeliveryNotifyEvent;
import java.util.List;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

/**
 * Stub de push: persiste subscriptions e registra envio. Sem VAPID configurado não dispara rede.
 */
@Service
public class PushDispatchService {

    private static final Logger log = LoggerFactory.getLogger(PushDispatchService.class);

    private final PushSubscriptionRepository subscriptions;
    private final String vapidPublicKey;

    public PushDispatchService(PushSubscriptionRepository subscriptions,
                               @Value("${slsmart.push.vapid-public-key:}") String vapidPublicKey) {
        this.subscriptions = subscriptions;
        this.vapidPublicKey = vapidPublicKey == null ? "" : vapidPublicKey;
    }

    @Transactional
    public PushSubscription subscribe(com.slsmart.experience.dto.PushSubscribeRequest request) {
        UUID tenantId = TenantContext.requireTenantId();
        UUID storeId = StoreContext.requireStoreId();
        UUID userId = CurrentPrincipal.require().subjectId();
        String endpoint = Normalizers.text(request.endpoint());
        PushSubscription row = subscriptions.findByTenantIdAndEndpoint(tenantId, endpoint)
                .orElseGet(() -> new PushSubscription(tenantId, storeId, userId, endpoint, request.p256dh(),
                        request.auth(), Normalizers.text(request.userAgent())));
        row.refresh(request.p256dh(), request.auth(), Normalizers.text(request.userAgent()));
        return subscriptions.saveAndFlush(row);
    }

    @Transactional
    public void unsubscribe(String endpoint) {
        subscriptions.findByTenantIdAndEndpoint(TenantContext.requireTenantId(), Normalizers.text(endpoint))
                .ifPresent(row -> {
                    row.deactivate();
                    subscriptions.save(row);
                });
    }

    public boolean vapidConfigured() {
        return !vapidPublicKey.isBlank();
    }

    public String vapidPublicKey() {
        return vapidPublicKey.isBlank() ? null : vapidPublicKey;
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void onDeliveryNotify(DeliveryNotifyEvent event) {
        try {
            TenantContext.callInTenant(event.tenantId(), () -> {
                StoreContext.set(event.storeId());
                try {
                    dispatch(event.storeId(), event.templateCode(), "Pedido " + event.templateCode());
                    return null;
                } finally {
                    StoreContext.clear();
                }
            });
        } catch (RuntimeException ex) {
            log.warn("Push não enviado: {}", ex.getMessage());
        }
    }

    void dispatch(UUID storeId, String title, String body) {
        List<PushSubscription> rows = subscriptions.findByStoreIdAndActiveTrue(storeId);
        if (rows.isEmpty()) {
            return;
        }
        if (!vapidConfigured()) {
            log.info("Push stub (sem VAPID): {} destinatário(s) — {} / {}", rows.size(), title, body);
            return;
        }
        // Provedor real (web-push) entra quando houver chave privada em volume — não inventamos aqui.
        log.info("Push preparado para {} inscrição(ões): {} — configure o envio web-push com a chave privada.",
                rows.size(), title);
    }
}
