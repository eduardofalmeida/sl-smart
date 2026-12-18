package com.slsmart.whatsapp.dto;

import com.slsmart.whatsapp.domain.DailySummaryDispatch;
import com.slsmart.whatsapp.domain.DailySummaryModel;
import com.slsmart.whatsapp.domain.DailySummaryRecipient;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Size;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/** Resumo do fechamento do dia por WhatsApp (D-128). */
public final class DailySummaryDtos {

    private DailySummaryDtos() {
    }

    /** {@code consent} precisa ser verdadeiro ao cadastrar e ao trocar o telefone. */
    public record RecipientRequest(
            @NotBlank @Size(max = 120) String name,
            @NotBlank @Size(max = 30) String phone,
            @NotEmpty Set<DailySummaryModel> models,
            Boolean active,
            Boolean consent) {
    }

    public record Recipient(UUID id, String name, String phone, List<DailySummaryModel> models, boolean active,
                            Instant consentAt, Long version) {
        public static Recipient of(DailySummaryRecipient row) {
            return new Recipient(row.getId(), row.getName(), row.getPhone(),
                    row.models().stream().sorted().toList(), row.isActive(), row.getConsentAt(), row.getVersion());
        }
    }

    public record Preview(LocalDate date, Instant from, Instant to, List<Message> messages) {
    }

    public record Message(DailySummaryModel model, String title, String text) {
    }

    /** Envio manual: sem modelos ou destinatários, vai tudo para todos os ativos. */
    public record SendRequest(LocalDate date, Set<DailySummaryModel> models, Set<UUID> recipientIds) {
    }

    public record SendResult(LocalDate date, int messages, List<String> recipients) {
    }

    public record Dispatch(UUID id, LocalDate date, DailySummaryModel model, String destination, String trigger,
                           UUID notificationId, Instant createdAt) {
        public static Dispatch of(DailySummaryDispatch row) {
            return new Dispatch(row.getId(), row.getBusinessDate(), row.getModel(), row.getDestination(),
                    row.getTriggerKind(), row.getNotificationId(), row.getCreatedAt());
        }
    }
}
