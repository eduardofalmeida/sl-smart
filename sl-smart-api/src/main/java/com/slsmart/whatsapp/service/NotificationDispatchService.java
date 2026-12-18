package com.slsmart.whatsapp.service;

import com.slsmart.delivery.domain.DeliveryOrder;
import com.slsmart.delivery.repository.DeliveryOrderRepository;
import com.slsmart.shared.tenant.StoreContext;
import com.slsmart.shared.tenant.TenantContext;
import com.slsmart.tenant.domain.Store;
import com.slsmart.tenant.repository.StoreRepository;
import com.slsmart.whatsapp.domain.IntegrationConfig;
import com.slsmart.whatsapp.domain.NotificationLog;
import com.slsmart.whatsapp.domain.NotificationStatus;
import com.slsmart.whatsapp.domain.WhatsAppProvider;
import com.slsmart.whatsapp.repository.IntegrationConfigRepository;
import com.slsmart.whatsapp.repository.NotificationLogRepository;
import io.micrometer.core.instrument.MeterRegistry;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Service
public class NotificationDispatchService {

    private static final int MAX_ATTEMPTS = 6;

    private final NotificationLogRepository logs;
    private final IntegrationConfigRepository integrations;
    private final DeliveryOrderRepository orders;
    private final StoreRepository stores;
    private final WhatsAppTemplateService templates;
    private final ConfiguredWhatsAppGateway gateway;
    private final MeterRegistry meters;
    private final Clock clock;

    public NotificationDispatchService(NotificationLogRepository logs, IntegrationConfigRepository integrations,
                                       DeliveryOrderRepository orders, StoreRepository stores,
                                       WhatsAppTemplateService templates, ConfiguredWhatsAppGateway gateway,
                                       MeterRegistry meters, Clock clock) {
        this.logs = logs;
        this.integrations = integrations;
        this.orders = orders;
        this.stores = stores;
        this.templates = templates;
        this.gateway = gateway;
        this.meters = meters;
        this.clock = clock;
    }

    /** Chamado após o commit do pedido: precisa de transação própria (D-128). */
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void enqueueAndSend(DeliveryNotifyEvent event) {
        String body = templates.render(event.templateCode(), variables(event.orderId()));
        NotificationLog row = logs.saveAndFlush(new NotificationLog(event.tenantId(), event.storeId(), event.orderId(),
                event.templateCode(), event.destination(), body, clock.instant()));
        attempt(row);
    }

    /** Enfileira mensagem avulsa (campanha); orderId nulo. */
    @Transactional
    public UUID enqueueRendered(String templateCode, String destination, Map<String, String> variables) {
        String body = templates.render(templateCode, variables == null ? Map.of() : variables);
        NotificationLog row = logs.saveAndFlush(new NotificationLog(TenantContext.requireTenantId(),
                StoreContext.requireStoreId(), null, templateCode, destination, body, clock.instant()));
        attempt(row);
        return row.getId();
    }

    /** Texto já pronto (resumo do dia, D-128): entra na fila com o código do modelo e tenta enviar. */
    @Transactional
    public UUID enqueueText(String templateCode, String destination, String body) {
        String text = body.length() > 2000 ? body.substring(0, 1997) + "..." : body;
        NotificationLog row = logs.saveAndFlush(new NotificationLog(TenantContext.requireTenantId(),
                StoreContext.requireStoreId(), null, templateCode, destination, text, clock.instant()));
        attempt(row);
        return row.getId();
    }

    @Transactional
    public String renderText(String templateCode, Map<String, String> variables) {
        return templates.render(templateCode, variables);
    }

    @Transactional
    public void attempt(NotificationLog row) {
        IntegrationConfig config = requireIntegration();
        WhatsAppProvider provider = config.isEnabled() ? config.getProvider() : WhatsAppProvider.NONE;
        WhatsAppSendResult result = gateway.send(provider, row.getDestination(), row.getBody());
        Instant now = clock.instant();
        if (result.sent()) {
            row.markSent(result.provider(), now);
            meters.counter("whatsapp_sent_total", "provider", result.provider()).increment();
        } else if (row.getAttempts() + 1 >= MAX_ATTEMPTS || provider == WhatsAppProvider.NONE) {
            row.markFallback(result.provider(), result.fallbackUrl(), result.error(), now);
            meters.counter("whatsapp_fallback_total", "provider",
                    result.provider() == null ? "NONE" : result.provider()).increment();
        } else {
            long minutes = (long) Math.pow(2, Math.max(row.getAttempts(), 0));
            row.markFailed(result.error(), now.plus(Duration.ofMinutes(minutes)), now);
            meters.counter("whatsapp_failed_total", "provider", provider.name()).increment();
        }
        logs.save(row);
    }

    @Transactional
    public void retryNow(NotificationLog row) {
        if (row.getStatus() == NotificationStatus.SENT) {
            return;
        }
        attempt(row);
    }

    private Map<String, String> variables(UUID orderId) {
        DeliveryOrder order = orders.findById(orderId).orElse(null);
        Store store = stores.findById(StoreContext.requireStoreId()).orElse(null);
        if (order == null) {
            return Map.of();
        }
        String items = order.getItems().stream()
                .map(item -> item.getQuantity().stripTrailingZeros().toPlainString() + " " + item.getDisplayName())
                .collect(Collectors.joining(", "));
        return Map.of(
                "store", store == null ? "" : store.getName(),
                "number", order.getNumber(),
                "code", order.getTrackingCode(),
                "customer", order.getCustomerName(),
                "phone", order.getCustomerPhone(),
                "total", order.getTotal().toPlainString(),
                "items", items,
                "address", order.addressLine(),
                "reason", order.getRejectReason() == null ? "" : order.getRejectReason());
    }

    IntegrationConfig requireIntegration() {
        return integrations.findByStoreIdAndKind(StoreContext.requireStoreId(), "WHATSAPP")
                .orElseGet(() -> integrations.saveAndFlush(
                        new IntegrationConfig(TenantContext.requireTenantId(), StoreContext.requireStoreId())));
    }

    boolean credentialsConfigured(WhatsAppProvider provider) {
        return gateway.credentialsConfigured(provider);
    }

    @Transactional
    public IntegrationConfig saveIntegration(IntegrationConfig row) {
        return integrations.saveAndFlush(row);
    }
}
