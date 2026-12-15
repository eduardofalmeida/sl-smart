package com.slsmart.experience.controller;

import com.slsmart.experience.dto.PushSubscribeRequest;
import com.slsmart.experience.service.PushDispatchService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/push")
@Tag(name = "Push", description = "Inscrições Web Push (VAPID). Sem chave = stub/log.")
@PreAuthorize("isAuthenticated()")
public class PushController {

    private final PushDispatchService push;

    public PushController(PushDispatchService push) {
        this.push = push;
    }

    @GetMapping("/config")
    @Operation(summary = "Chave pública VAPID (se configurada)")
    public Map<String, Object> config() {
        return Map.of(
                "vapidConfigured", push.vapidConfigured(),
                "vapidPublicKey", push.vapidPublicKey() == null ? "" : push.vapidPublicKey());
    }

    @PostMapping("/subscribe")
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Registrar inscrição push da loja ativa")
    public Map<String, Object> subscribe(@Valid @RequestBody PushSubscribeRequest request) {
        var row = push.subscribe(request);
        return Map.of("id", row.getId(), "endpoint", row.getEndpoint(), "active", row.isActive());
    }

    @DeleteMapping("/subscribe")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(summary = "Desativar inscrição")
    public void unsubscribe(@RequestParam String endpoint) {
        push.unsubscribe(endpoint);
    }
}
