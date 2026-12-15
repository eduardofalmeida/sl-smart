package com.slsmart.sales.controller;

import com.slsmart.sales.payments.PaymentWebhookAck;
import com.slsmart.sales.payments.PaymentWebhookService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/public/webhooks/payments")
@Tag(name = "Webhooks de pagamento", description = "Confirmação de PIX pelo PSP (stub). Segredo da empresa via header.")
public class PaymentWebhookController {

    private final PaymentWebhookService webhooks;

    public PaymentWebhookController(PaymentWebhookService webhooks) {
        this.webhooks = webhooks;
    }

    @PostMapping("/{tenantId}/stub")
    @ResponseStatus(HttpStatus.OK)
    @Operation(summary = "Confirmar cobrança stub", description = "Header X-Webhook-Secret obrigatório.")
    public PaymentWebhookAck stubConfirm(@PathVariable UUID tenantId,
                                         @RequestHeader(value = "X-Webhook-Secret", required = false) String secret,
                                         @Valid @RequestBody StubConfirmRequest body) {
        return webhooks.confirmStub(tenantId, secret, body.externalRef());
    }

    public record StubConfirmRequest(@NotBlank @Size(max = 80) String externalRef) {
    }
}
