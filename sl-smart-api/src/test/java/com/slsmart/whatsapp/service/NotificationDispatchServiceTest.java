package com.slsmart.whatsapp.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.slsmart.delivery.repository.DeliveryOrderRepository;
import com.slsmart.shared.tenant.StoreContext;
import com.slsmart.shared.tenant.TenantContext;
import com.slsmart.tenant.repository.StoreRepository;
import com.slsmart.whatsapp.domain.IntegrationConfig;
import com.slsmart.whatsapp.domain.NotificationLog;
import com.slsmart.whatsapp.domain.NotificationStatus;
import com.slsmart.whatsapp.domain.WhatsAppProvider;
import com.slsmart.whatsapp.repository.IntegrationConfigRepository;
import com.slsmart.whatsapp.repository.NotificationLogRepository;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class NotificationDispatchServiceTest {

    @Mock private NotificationLogRepository logs;
    @Mock private IntegrationConfigRepository integrations;
    @Mock private DeliveryOrderRepository orders;
    @Mock private StoreRepository stores;
    @Mock private WhatsAppTemplateService templates;
    @Mock private ConfiguredWhatsAppGateway gateway;

    private NotificationDispatchService service;
    private final UUID tenantId = UUID.randomUUID();
    private final UUID storeId = UUID.randomUUID();
    private final Clock clock = Clock.fixed(Instant.parse("2026-11-03T15:00:00Z"), ZoneOffset.UTC);

    @BeforeEach
    void setUp() {
        service = new NotificationDispatchService(logs, integrations, orders, stores, templates, gateway,
                new SimpleMeterRegistry(), clock);
        TenantContext.enterTenant(tenantId);
        StoreContext.set(storeId);
    }

    @AfterEach
    void tearDown() {
        TenantContext.clear();
        StoreContext.clear();
    }

    @Test
    void marksFallbackWhenProviderIsNone() {
        IntegrationConfig config = new IntegrationConfig(tenantId, storeId);
        when(integrations.findByStoreIdAndKind(storeId, "WHATSAPP")).thenReturn(Optional.of(config));
        when(gateway.send(eq(WhatsAppProvider.NONE), any(), any()))
                .thenReturn(new WhatsAppSendResult(false, "NONE", "https://wa.me/11", "fallback"));
        when(logs.save(any())).thenAnswer(invocation -> invocation.getArgument(0));

        NotificationLog row = new NotificationLog(tenantId, storeId, null, "CUSTOMER_NEW", "11999990000",
                "Olá", clock.instant());
        service.attempt(row);

        ArgumentCaptor<NotificationLog> captor = ArgumentCaptor.forClass(NotificationLog.class);
        verify(logs).save(captor.capture());
        assertThat(captor.getValue().getStatus()).isEqualTo(NotificationStatus.FALLBACK);
        assertThat(captor.getValue().getFallbackUrl()).isEqualTo("https://wa.me/11");
    }

    @Test
    void marksSentWhenGatewaySucceeds() {
        IntegrationConfig config = new IntegrationConfig(tenantId, storeId);
        config.update(WhatsAppProvider.META, true, null);
        when(integrations.findByStoreIdAndKind(storeId, "WHATSAPP")).thenReturn(Optional.of(config));
        when(gateway.send(eq(WhatsAppProvider.META), any(), any()))
                .thenReturn(new WhatsAppSendResult(true, "META", null, null));
        when(logs.save(any())).thenAnswer(invocation -> invocation.getArgument(0));

        NotificationLog row = new NotificationLog(tenantId, storeId, null, "CUSTOMER_NEW", "11999990000",
                "Olá", clock.instant());
        service.attempt(row);

        ArgumentCaptor<NotificationLog> captor = ArgumentCaptor.forClass(NotificationLog.class);
        verify(logs).save(captor.capture());
        assertThat(captor.getValue().getStatus()).isEqualTo(NotificationStatus.SENT);
        assertThat(captor.getValue().getProvider()).isEqualTo("META");
    }
}
