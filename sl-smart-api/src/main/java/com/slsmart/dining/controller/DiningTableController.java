package com.slsmart.dining.controller;

import com.slsmart.dining.dto.DiningTableRequest;
import com.slsmart.dining.dto.DiningTableResponse;
import com.slsmart.dining.dto.TableLayoutRequest;
import com.slsmart.dining.service.DiningTableService;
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
@RequestMapping("/api/v1/dining-tables")
@Tag(name = "Mesas", description = "Mapa de mesas da loja ativa (X-Store-Id)")
public class DiningTableController {

    private final DiningTableService service;

    public DiningTableController(DiningTableService service) {
        this.service = service;
    }

    @GetMapping
    @PreAuthorize("hasAuthority('TAB_MANAGE')")
    @Operation(summary = "Listar mesas")
    public List<DiningTableResponse> list() {
        return service.list();
    }

    @PostMapping
    @PreAuthorize("hasAuthority('SETTINGS_MANAGE')")
    @Operation(summary = "Cadastrar mesa")
    public ResponseEntity<DiningTableResponse> create(@Valid @RequestBody DiningTableRequest request) {
        DiningTableResponse created = service.create(request);
        return ResponseEntity.created(URI.create("/api/v1/dining-tables/" + created.id())).body(created);
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasAuthority('SETTINGS_MANAGE')")
    @Operation(summary = "Alterar mesa")
    public DiningTableResponse update(@PathVariable UUID id, @Valid @RequestBody DiningTableRequest request) {
        return service.update(id, request);
    }

    @PostMapping("/layout")
    @PreAuthorize("hasAuthority('SETTINGS_MANAGE')")
    @Operation(summary = "Reposicionar mesas no mapa")
    public List<DiningTableResponse> layout(@Valid @RequestBody TableLayoutRequest request) {
        return service.layout(request);
    }

    @PostMapping("/{id}/activate")
    @PreAuthorize("hasAuthority('SETTINGS_MANAGE')")
    @Operation(summary = "Ativar mesa")
    public DiningTableResponse activate(@PathVariable UUID id) {
        return service.activate(id);
    }

    @PostMapping("/{id}/deactivate")
    @PreAuthorize("hasAuthority('SETTINGS_MANAGE')")
    @Operation(summary = "Desativar mesa")
    public DiningTableResponse deactivate(@PathVariable UUID id) {
        return service.deactivate(id);
    }

    @PostMapping("/{id}/reserve")
    @PreAuthorize("hasAuthority('TAB_MANAGE')")
    @Operation(summary = "Reservar mesa livre")
    public DiningTableResponse reserve(@PathVariable UUID id) {
        return service.reserve(id);
    }

    @PostMapping("/{id}/unreserve")
    @PreAuthorize("hasAuthority('TAB_MANAGE')")
    @Operation(summary = "Liberar reserva")
    public DiningTableResponse unreserve(@PathVariable UUID id) {
        return service.unreserve(id);
    }
}
