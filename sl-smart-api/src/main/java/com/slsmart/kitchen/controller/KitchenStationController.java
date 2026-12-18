package com.slsmart.kitchen.controller;

import com.slsmart.kitchen.dto.KitchenStationRequest;
import com.slsmart.kitchen.dto.KitchenStationResponse;
import com.slsmart.kitchen.service.KitchenStationService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.net.URI;
import java.util.List;
import java.util.UUID;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/kitchen/stations")
@Tag(name = "Estações de cozinha", description = "Estações do KDS da loja ativa")
public class KitchenStationController {

    private final KitchenStationService service;

    public KitchenStationController(KitchenStationService service) {
        this.service = service;
    }

    @GetMapping
    @PreAuthorize("hasAnyAuthority('KITCHEN_VIEW', 'TAB_MANAGE', 'SETTINGS_MANAGE', 'CATALOG_MANAGE')")
    @Operation(summary = "Listar estações", description = "Na primeira consulta da loja, cria as estações padrão.")
    public List<KitchenStationResponse> list() {
        return service.list();
    }

    @PostMapping
    @PreAuthorize("hasAuthority('SETTINGS_MANAGE')")
    @Operation(summary = "Cadastrar estação")
    public ResponseEntity<KitchenStationResponse> create(@Valid @RequestBody KitchenStationRequest request) {
        KitchenStationResponse created = service.create(request);
        return ResponseEntity.created(URI.create("/api/v1/kitchen/stations/" + created.id())).body(created);
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasAuthority('SETTINGS_MANAGE')")
    @Operation(summary = "Alterar estação")
    public KitchenStationResponse update(@PathVariable UUID id, @Valid @RequestBody KitchenStationRequest request) {
        return service.update(id, request);
    }

    @PostMapping("/{id}/activate")
    @PreAuthorize("hasAuthority('SETTINGS_MANAGE')")
    @Operation(summary = "Ativar estação")
    public KitchenStationResponse activate(@PathVariable UUID id) {
        return service.activate(id);
    }

    @PostMapping("/{id}/deactivate")
    @PreAuthorize("hasAuthority('SETTINGS_MANAGE')")
    @Operation(summary = "Desativar estação")
    public KitchenStationResponse deactivate(@PathVariable UUID id) {
        return service.deactivate(id);
    }
}
