package com.slsmart.whatsapp.dto;

import com.slsmart.whatsapp.domain.IntegrationConfig;
import com.slsmart.whatsapp.domain.NotificationLog;
import com.slsmart.whatsapp.domain.NotificationStatus;
import com.slsmart.whatsapp.domain.WhatsAppProvider;
import com.slsmart.whatsapp.domain.WhatsAppTemplate;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.Instant;
import java.util.UUID;

public final class WhatsAppDtos {

    private WhatsAppDtos() {
    }

    public record Template(UUID id, String code, String name, String body, boolean active, Long version) {
        public static Template of(WhatsAppTemplate row) {
            return new Template(row.getId(), row.getCode(), row.getName(), row.getBody(), row.isActive(),
                    row.getVersion());
        }
    }

    public record TemplateUpdate(
            @NotBlank @Size(max = 80) String name,
            @NotBlank @Size(max = 1000) String body,
            boolean active,
            @NotNull Long version) {
    }

    public record Integration(WhatsAppProvider provider, boolean enabled, String extra,
                              boolean credentialsConfigured, Long version) {
        public static Integration of(IntegrationConfig row, boolean credentialsConfigured) {
            return new Integration(row.getProvider(), row.isEnabled(), row.getExtra(), credentialsConfigured,
                    row.getVersion());
        }
    }

    public record QueueSummary(long pending, long failed, long fallback, long sent24h) {
    }

    public record IntegrationUpdate(
            @NotNull WhatsAppProvider provider,
            boolean enabled,
            @Size(max = 500) String extra,
            @NotNull Long version) {
    }

    public record LogRow(
            UUID id,
            String templateCode,
            String destination,
            NotificationStatus status,
            int attempts,
            String lastError,
            String provider,
            String fallbackUrl,
            Instant createdAt) {
        public static LogRow of(NotificationLog row) {
            return new LogRow(row.getId(), row.getTemplateCode(), row.getDestination(), row.getStatus(),
                    row.getAttempts(), row.getLastError(), row.getProvider(), row.getFallbackUrl(),
                    row.getCreatedAt());
        }
    }
}
