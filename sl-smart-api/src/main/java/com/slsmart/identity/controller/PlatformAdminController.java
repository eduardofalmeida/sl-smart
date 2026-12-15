package com.slsmart.identity.controller;

import com.slsmart.identity.dto.PlatformAdminCreateRequest;
import com.slsmart.identity.dto.PlatformAdminResponse;
import com.slsmart.identity.service.PlatformAdminService;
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
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/platform/admins")
@Tag(name = "Plataforma — Administradores", description = "Administradores da plataforma, fora de qualquer empresa")
@PreAuthorize("hasRole('PLATFORM_ADMIN')")
public class PlatformAdminController {

    private final PlatformAdminService service;

    public PlatformAdminController(PlatformAdminService service) {
        this.service = service;
    }

    @GetMapping
    @Operation(summary = "Listar administradores", description = "Sem hash de senha, tentativas de login ou token.")
    public List<PlatformAdminResponse> list() {
        return service.list();
    }

    @PostMapping
    @Operation(summary = "Cadastrar administrador", description = "Senha provisória, com troca obrigatória no primeiro acesso.")
    public ResponseEntity<PlatformAdminResponse> create(@Valid @RequestBody PlatformAdminCreateRequest request) {
        PlatformAdminResponse created = service.create(request);
        return ResponseEntity.created(URI.create("/api/v1/platform/admins/" + created.id())).body(created);
    }

    @PostMapping("/{id}/deactivate")
    @Operation(summary = "Desativar administrador",
            description = "Revoga as sessões. Não desativa a si mesmo nem o último administrador ativo.")
    public PlatformAdminResponse deactivate(@PathVariable UUID id) {
        return service.deactivate(id);
    }

    @PostMapping("/{id}/activate")
    @Operation(summary = "Reativar administrador")
    public PlatformAdminResponse activate(@PathVariable UUID id) {
        return service.activate(id);
    }
}
