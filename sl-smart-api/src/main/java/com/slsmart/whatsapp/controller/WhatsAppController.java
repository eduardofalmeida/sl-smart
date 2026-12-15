package com.slsmart.whatsapp.controller;

import com.slsmart.whatsapp.domain.NotificationStatus;
import com.slsmart.whatsapp.dto.WhatsAppDtos;
import com.slsmart.whatsapp.service.NotificationService;
import com.slsmart.whatsapp.service.WhatsAppTemplateService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.util.List;
import java.util.UUID;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/whatsapp")
@Tag(name = "WhatsApp", description = "Templates, integração e fila de mensagens")
@PreAuthorize("hasAnyAuthority('DELIVERY_MANAGE', 'SETTINGS_MANAGE')")
public class WhatsAppController {

    private final WhatsAppTemplateService templates;
    private final NotificationService notifications;

    public WhatsAppController(WhatsAppTemplateService templates, NotificationService notifications) {
        this.templates = templates;
        this.notifications = notifications;
    }

    @GetMapping("/templates")
    @Operation(summary = "Modelos da loja")
    public List<WhatsAppDtos.Template> templates() {
        return templates.list();
    }

    @PutMapping("/templates/{id}")
    @Operation(summary = "Editar modelo")
    public WhatsAppDtos.Template updateTemplate(@PathVariable UUID id,
                                                @Valid @RequestBody WhatsAppDtos.TemplateUpdate request) {
        return templates.update(id, request);
    }

    @GetMapping("/integration")
    @Operation(summary = "Provedor WhatsApp da loja")
    public WhatsAppDtos.Integration integration() {
        return notifications.getIntegration();
    }

    @PutMapping("/integration")
    @Operation(summary = "Alterar provedor (credenciais vêm do ambiente)")
    public WhatsAppDtos.Integration updateIntegration(@Valid @RequestBody WhatsAppDtos.IntegrationUpdate request) {
        return notifications.updateIntegration(request);
    }

    @GetMapping("/logs")
    @Operation(summary = "Fila e histórico de envios")
    public List<WhatsAppDtos.LogRow> logs(@RequestParam(required = false) NotificationStatus status) {
        return notifications.listLogs(status);
    }

    @GetMapping("/queue/summary")
    @Operation(summary = "Contadores da fila WhatsApp")
    public WhatsAppDtos.QueueSummary queueSummary() {
        return notifications.queueSummary();
    }

    @PostMapping("/logs/{id}/retry")
    @Operation(summary = "Reenviar mensagem com falha ou fallback")
    public WhatsAppDtos.LogRow retry(@PathVariable UUID id) {
        return notifications.retryLog(id);
    }
}
