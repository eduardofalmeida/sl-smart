package com.slsmart.whatsapp.controller;

import com.slsmart.whatsapp.dto.DailySummaryDtos;
import com.slsmart.whatsapp.service.DailySummaryService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/daily-summary")
@Tag(name = "Resumo do dia", description = "Resumo do fechamento do dia por WhatsApp (D-128)")
@PreAuthorize("hasAuthority('SETTINGS_MANAGE')")
public class DailySummaryController {

    private final DailySummaryService summaries;

    public DailySummaryController(DailySummaryService summaries) {
        this.summaries = summaries;
    }

    @GetMapping("/recipients")
    @Operation(summary = "Destinatários da loja")
    public List<DailySummaryDtos.Recipient> recipients() {
        return summaries.listRecipients();
    }

    @PostMapping("/recipients")
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Cadastrar destinatário (consentimento obrigatório)")
    public DailySummaryDtos.Recipient create(@Valid @RequestBody DailySummaryDtos.RecipientRequest request) {
        return summaries.createRecipient(request);
    }

    @PutMapping("/recipients/{id}")
    @Operation(summary = "Alterar destinatário")
    public DailySummaryDtos.Recipient update(@PathVariable UUID id,
                                             @Valid @RequestBody DailySummaryDtos.RecipientRequest request) {
        return summaries.updateRecipient(id, request);
    }

    @DeleteMapping("/recipients/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(summary = "Remover destinatário")
    public void delete(@PathVariable UUID id) {
        summaries.deleteRecipient(id);
    }

    @GetMapping("/preview")
    @PreAuthorize("hasAnyAuthority('SETTINGS_MANAGE', 'REPORTS_VIEW')")
    @Operation(summary = "Prévia das mensagens do dia")
    public DailySummaryDtos.Preview preview(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date) {
        return summaries.preview(date);
    }

    @PostMapping("/send")
    @Operation(summary = "Enviar agora (reenvio explícito e auditado)")
    public DailySummaryDtos.SendResult send(@RequestBody(required = false) DailySummaryDtos.SendRequest request) {
        return summaries.sendNow(request);
    }

    @GetMapping("/dispatches")
    @Operation(summary = "Últimos envios do resumo")
    public List<DailySummaryDtos.Dispatch> dispatches() {
        return summaries.history();
    }
}
