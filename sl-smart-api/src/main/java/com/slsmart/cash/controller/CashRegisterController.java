package com.slsmart.cash.controller;

import com.slsmart.cash.dto.CashRegisterRequest;
import com.slsmart.cash.dto.CashRegisterResponse;
import com.slsmart.cash.service.CashRegisterService;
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
@RequestMapping("/api/v1/cash/registers")
@Tag(name = "Terminais de caixa", description = "Terminais da loja ativa (X-Store-Id)")
public class CashRegisterController {

    private final CashRegisterService service;

    public CashRegisterController(CashRegisterService service) {
        this.service = service;
    }

    @GetMapping
    @PreAuthorize("hasAnyAuthority('CASHIER_OPEN', 'SETTINGS_MANAGE', 'PDV_ACCESS')")
    @Operation(summary = "Listar terminais")
    public List<CashRegisterResponse> list() {
        return service.list();
    }

    @PostMapping
    @PreAuthorize("hasAuthority('SETTINGS_MANAGE')")
    @Operation(summary = "Cadastrar terminal")
    public ResponseEntity<CashRegisterResponse> create(@Valid @RequestBody CashRegisterRequest request) {
        CashRegisterResponse created = service.create(request);
        return ResponseEntity.created(URI.create("/api/v1/cash/registers/" + created.id())).body(created);
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasAuthority('SETTINGS_MANAGE')")
    @Operation(summary = "Renomear terminal")
    public CashRegisterResponse update(@PathVariable UUID id, @Valid @RequestBody CashRegisterRequest request) {
        return service.update(id, request);
    }

    @PostMapping("/{id}/activate")
    @PreAuthorize("hasAuthority('SETTINGS_MANAGE')")
    @Operation(summary = "Ativar terminal")
    public CashRegisterResponse activate(@PathVariable UUID id) {
        return service.activate(id);
    }

    @PostMapping("/{id}/deactivate")
    @PreAuthorize("hasAuthority('SETTINGS_MANAGE')")
    @Operation(summary = "Desativar terminal")
    public CashRegisterResponse deactivate(@PathVariable UUID id) {
        return service.deactivate(id);
    }
}
