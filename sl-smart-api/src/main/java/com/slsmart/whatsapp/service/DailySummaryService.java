package com.slsmart.whatsapp.service;

import com.slsmart.cash.service.CashDayQuery;
import com.slsmart.shared.audit.AuditActions;
import com.slsmart.shared.audit.AuditEvent;
import com.slsmart.shared.exception.BusinessRuleException;
import com.slsmart.shared.exception.ErrorDetail;
import com.slsmart.shared.security.CurrentPrincipal;
import com.slsmart.shared.tenant.CrossTenantGuard;
import com.slsmart.shared.tenant.StoreContext;
import com.slsmart.shared.tenant.TenantContext;
import com.slsmart.shared.validation.Normalizers;
import com.slsmart.tenant.domain.Store;
import com.slsmart.tenant.repository.StoreRepository;
import com.slsmart.whatsapp.domain.DailySummaryModel;
import com.slsmart.whatsapp.domain.DailySummaryRecipient;
import com.slsmart.whatsapp.dto.DailySummaryDtos;
import com.slsmart.whatsapp.repository.DailySummaryDispatchRepository;
import com.slsmart.whatsapp.repository.DailySummaryRecipientRepository;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * Resumo do fechamento do dia por WhatsApp (D-128). O automático sai quando o último caixa aberto da loja fecha,
 * uma vez por loja, dia, modelo e destinatário; o manual ("Enviar agora") sempre envia e fica na auditoria.
 * Tudo passa pela fila do WhatsApp (notification_log): falha de envio não afeta o caixa.
 */
@Service
public class DailySummaryService {

    static final String AUTO = "AUTO";
    static final String MANUAL = "MANUAL";
    private static final String ENTITY = "DAILY_SUMMARY_RECIPIENT";
    private static final ZoneId DEFAULT_ZONE = ZoneId.of("America/Sao_Paulo");

    private final DailySummaryRecipientRepository recipients;
    private final DailySummaryDispatchRepository dispatches;
    private final DailySummaryComposer composer;
    private final NotificationDispatchService notifications;
    private final CashDayQuery cash;
    private final StoreRepository stores;
    private final CrossTenantGuard crossTenantGuard;
    private final ApplicationEventPublisher events;
    private final Clock clock;

    @SuppressWarnings("java:S107")
    public DailySummaryService(DailySummaryRecipientRepository recipients, DailySummaryDispatchRepository dispatches,
                               DailySummaryComposer composer, NotificationDispatchService notifications,
                               CashDayQuery cash, StoreRepository stores,
                               CrossTenantGuard crossTenantGuard, ApplicationEventPublisher events, Clock clock) {
        this.recipients = recipients;
        this.dispatches = dispatches;
        this.composer = composer;
        this.notifications = notifications;
        this.cash = cash;
        this.stores = stores;
        this.crossTenantGuard = crossTenantGuard;
        this.events = events;
        this.clock = clock;
    }

    @Transactional(readOnly = true)
    public List<DailySummaryDtos.Recipient> listRecipients() {
        return recipients.findByStoreIdOrderByNameAsc(StoreContext.requireStoreId()).stream()
                .map(DailySummaryDtos.Recipient::of).toList();
    }

    @Transactional
    public DailySummaryDtos.Recipient createRecipient(DailySummaryDtos.RecipientRequest request) {
        UUID storeId = StoreContext.requireStoreId();
        String phone = phone(request.phone());
        requireConsent(request.consent());
        if (recipients.existsByStoreIdAndPhone(storeId, phone)) {
            throw new BusinessRuleException("Este telefone já recebe o resumo desta loja.");
        }
        DailySummaryRecipient row = new DailySummaryRecipient(TenantContext.requireTenantId(), storeId, phone,
                clock.instant(), CurrentPrincipal.require().subjectId());
        row.update(name(request.name()), request.models(), request.active() == null || request.active());
        DailySummaryDtos.Recipient saved = DailySummaryDtos.Recipient.of(recipients.saveAndFlush(row));
        events.publishEvent(AuditEvent.of(AuditActions.DAILY_SUMMARY_RECIPIENT_SAVED).entity(ENTITY, saved.id())
                .change(null, saved).build());
        return saved;
    }

    @Transactional
    public DailySummaryDtos.Recipient updateRecipient(UUID id, DailySummaryDtos.RecipientRequest request) {
        UUID storeId = StoreContext.requireStoreId();
        DailySummaryRecipient row = find(id);
        DailySummaryDtos.Recipient before = DailySummaryDtos.Recipient.of(row);
        String phone = phone(request.phone());
        if (!phone.equals(row.getPhone())) {
            requireConsent(request.consent());
            if (recipients.existsByStoreIdAndPhoneAndIdNot(storeId, phone, id)) {
                throw new BusinessRuleException("Este telefone já recebe o resumo desta loja.");
            }
            row.changePhone(phone, clock.instant(), CurrentPrincipal.require().subjectId());
        }
        row.update(name(request.name()), request.models(), request.active() == null || request.active());
        DailySummaryDtos.Recipient saved = DailySummaryDtos.Recipient.of(recipients.saveAndFlush(row));
        events.publishEvent(AuditEvent.of(AuditActions.DAILY_SUMMARY_RECIPIENT_SAVED).entity(ENTITY, id)
                .change(before, saved).build());
        return saved;
    }

    @Transactional
    public void deleteRecipient(UUID id) {
        DailySummaryRecipient row = find(id);
        DailySummaryDtos.Recipient before = DailySummaryDtos.Recipient.of(row);
        recipients.delete(row);
        recipients.flush();
        events.publishEvent(AuditEvent.of(AuditActions.DAILY_SUMMARY_RECIPIENT_DELETED).entity(ENTITY, id)
                .change(before, null).build());
    }

    /** Prévia das mensagens do dia, como sairiam agora. Sem data, o dia de hoje na loja. */
    @Transactional
    public DailySummaryDtos.Preview preview(LocalDate date) {
        Store store = store();
        DailySummaryComposer.Period period = composer.period(date == null ? today(store) : date, zone(store));
        Map<DailySummaryModel, String> rendered = render(store, period);
        List<DailySummaryDtos.Message> messages = rendered.entrySet().stream()
                .map(entry -> new DailySummaryDtos.Message(entry.getKey(), entry.getKey().title(), entry.getValue()))
                .toList();
        return new DailySummaryDtos.Preview(period.date(), period.from(), period.to(), messages);
    }

    /** "Enviar agora": reenvio explícito, sempre envia e fica na auditoria. */
    @Transactional
    public DailySummaryDtos.SendResult sendNow(DailySummaryDtos.SendRequest request) {
        Store store = store();
        LocalDate date = request == null || request.date() == null ? today(store) : request.date();
        Set<DailySummaryModel> models = request == null || request.models() == null || request.models().isEmpty()
                ? EnumSet.allOf(DailySummaryModel.class) : request.models();
        Set<UUID> only = request == null || request.recipientIds() == null ? Set.of() : request.recipientIds();
        List<DailySummaryRecipient> targets = recipients.findByStoreIdAndActiveTrueOrderByNameAsc(store.getId())
                .stream().filter(recipient -> only.isEmpty() || only.contains(recipient.getId())).toList();
        if (targets.isEmpty()) {
            throw new BusinessRuleException("Cadastre um destinatário ativo para enviar o resumo.");
        }
        Map<DailySummaryModel, String> rendered = render(store, composer.period(date, zone(store)));
        UUID actor = CurrentPrincipal.require().subjectId();
        int messages = 0;
        List<String> names = new ArrayList<>();
        for (DailySummaryRecipient recipient : targets) {
            int before = messages;
            for (DailySummaryModel model : recipient.models()) {
                if (models.contains(model) && send(store, date, model, recipient, rendered.get(model), MANUAL, actor)) {
                    messages++;
                }
            }
            if (messages > before) {
                names.add(recipient.getName());
            }
        }
        if (messages == 0) {
            throw new BusinessRuleException("Nenhum destinatário ativo recebe os modelos escolhidos.");
        }
        DailySummaryDtos.SendResult result = new DailySummaryDtos.SendResult(date, messages, names);
        events.publishEvent(AuditEvent.of(AuditActions.DAILY_SUMMARY_SENT).entity("STORE", store.getId())
                .change(null, result).build());
        return result;
    }

    @Transactional(readOnly = true)
    public List<DailySummaryDtos.Dispatch> history() {
        return dispatches.findByStoreIdOrderByCreatedAtDesc(StoreContext.requireStoreId(), PageRequest.of(0, 50))
                .stream().map(DailySummaryDtos.Dispatch::of).toList();
    }

    /**
     * Fechamento de caixa confirmado: se era o último aberto da loja, envia o resumo do dia de operação
     * (a data de abertura do caixa, no fuso da loja). Devolve quantas mensagens entraram na fila.
     */
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public int sendAfterClose(Instant sessionOpenedAt) {
        Store store = store();
        if (cash.openSessions() > 0) {
            return 0;
        }
        List<DailySummaryRecipient> targets = recipients.findByStoreIdAndActiveTrueOrderByNameAsc(store.getId());
        if (targets.isEmpty()) {
            return 0;
        }
        LocalDate date = LocalDate.ofInstant(sessionOpenedAt, zone(store));
        Map<DailySummaryModel, String> rendered = null;
        int messages = 0;
        for (DailySummaryRecipient recipient : targets) {
            for (DailySummaryModel model : recipient.models()) {
                if (rendered == null) {
                    rendered = render(store, composer.period(date, zone(store)));
                }
                if (send(store, date, model, recipient, rendered.get(model), AUTO, null)) {
                    messages++;
                }
            }
        }
        return messages;
    }

    private boolean send(Store store, LocalDate date, DailySummaryModel model, DailySummaryRecipient recipient,
                         String text, String trigger, UUID actor) {
        UUID dispatchId = UUID.randomUUID();
        int inserted = dispatches.register(dispatchId, store.getTenantId(), store.getId(), date, model.name(),
                recipient.getId(), recipient.getPhone(), trigger, actor, clock.instant());
        if (inserted == 0) {
            return false;
        }
        UUID notification = notifications.enqueueText(model.templateCode(), recipient.getPhone(), text);
        dispatches.linkNotification(dispatchId, notification);
        return true;
    }

    private Map<DailySummaryModel, String> render(Store store, DailySummaryComposer.Period period) {
        Map<DailySummaryModel, String> summaries = composer.compose(period);
        Map<DailySummaryModel, String> rendered = new LinkedHashMap<>();
        for (DailySummaryModel model : DailySummaryModel.values()) {
            rendered.put(model, notifications.renderText(model.templateCode(), Map.of(
                    "store", store.getName(),
                    "date", DailySummaryComposer.date(period.date()),
                    "title", model.title(),
                    "summary", summaries.get(model))));
        }
        return rendered;
    }

    private DailySummaryRecipient find(UUID id) {
        return recipients.findByIdAndStoreId(id, StoreContext.requireStoreId())
                .orElseThrow(() -> crossTenantGuard.notFound(ENTITY, id, "Destinatário do resumo"));
    }

    private Store store() {
        UUID storeId = StoreContext.requireStoreId();
        return stores.findByIdAndTenantId(storeId, TenantContext.requireTenantId())
                .orElseThrow(() -> crossTenantGuard.notFound("STORE", storeId, "Loja"));
    }

    private LocalDate today(Store store) {
        return LocalDate.ofInstant(clock.instant(), zone(store));
    }

    static ZoneId zone(Store store) {
        try {
            return store.getTimezone() == null ? DEFAULT_ZONE : ZoneId.of(store.getTimezone());
        } catch (java.time.DateTimeException ex) {
            return DEFAULT_ZONE;
        }
    }

    /** Telefone brasileiro com DDD; guarda só dígitos com DDI 55. */
    static String phone(String value) {
        String digits = Normalizers.phone(value);
        digits = digits == null ? "" : digits.replace("+", "");
        if (digits.length() == 10 || digits.length() == 11) {
            digits = "55" + digits;
        }
        if (!digits.matches("55\\d{10,11}")) {
            throw invalid("phone", "Informe o telefone com DDD (ex.: 11 91234-5678).");
        }
        return digits;
    }

    private static String name(String value) {
        String name = Normalizers.text(value);
        if (name == null) {
            throw invalid("name", "Informe o nome do destinatário.");
        }
        return name;
    }

    private static void requireConsent(Boolean consent) {
        if (!Boolean.TRUE.equals(consent)) {
            throw invalid("consent", "Confirme que o destinatário autorizou receber o resumo por WhatsApp.");
        }
    }

    private static BusinessRuleException invalid(String field, String message) {
        return new BusinessRuleException(message, List.of(new ErrorDetail(field, message, "Invalid")));
    }
}
