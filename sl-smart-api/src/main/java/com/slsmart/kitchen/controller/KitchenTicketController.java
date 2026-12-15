package com.slsmart.kitchen.controller;

import com.slsmart.kitchen.dto.AdvanceTicketRequest;
import com.slsmart.kitchen.dto.KitchenTicketResponse;
import com.slsmart.kitchen.service.KitchenTicketService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.util.List;
import java.util.UUID;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/kitchen/tickets")
@Tag(name = "KDS", description = "Painel de produção em tempo real")
@PreAuthorize("hasAuthority('KITCHEN_VIEW')")
public class KitchenTicketController {

    private final KitchenTicketService service;

    public KitchenTicketController(KitchenTicketService service) {
        this.service = service;
    }

    @GetMapping
    @Operation(summary = "Listar tickets abertos", description = "Opcionalmente filtrado por estação. Atraso é calculado no servidor.")
    public List<KitchenTicketResponse> list(@RequestParam(required = false) UUID stationId) {
        return service.list(stationId);
    }

    @PostMapping("/{id}/advance")
    @Operation(summary = "Avançar todos os itens na coluna atual do ticket")
    public KitchenTicketResponse advance(@PathVariable UUID id, @Valid @RequestBody AdvanceTicketRequest request) {
        return service.advance(id, request.status());
    }

    @PostMapping("/{id}/items/{itemId}/advance")
    @Operation(summary = "Avançar um item do ticket")
    public KitchenTicketResponse advanceItem(@PathVariable UUID id, @PathVariable UUID itemId,
                                             @Valid @RequestBody AdvanceTicketRequest request) {
        return service.advanceItem(id, itemId, request.status());
    }
}
