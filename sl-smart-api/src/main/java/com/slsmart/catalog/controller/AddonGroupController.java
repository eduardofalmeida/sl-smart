package com.slsmart.catalog.controller;

import com.slsmart.catalog.dto.AddonGroupRequest;
import com.slsmart.catalog.dto.AddonGroupResponse;
import com.slsmart.catalog.service.AddonGroupService;
import com.slsmart.shared.dto.StatusChangeRequest;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.net.URI;
import java.util.List;
import java.util.UUID;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/catalog/addon-groups")
@Tag(name = "Catálogo — adicionais", description = "Grupos de adicionais (opções pagas ou gratuitas escolhidas na venda)")
public class AddonGroupController {

    private final AddonGroupService addonGroupService;

    public AddonGroupController(AddonGroupService addonGroupService) {
        this.addonGroupService = addonGroupService;
    }

    @GetMapping
    @PreAuthorize("hasAuthority('CATALOG_VIEW')")
    @Operation(summary = "Listar grupos de adicionais")
    public List<AddonGroupResponse> list() {
        return addonGroupService.list();
    }

    @GetMapping("/{id}")
    @PreAuthorize("hasAuthority('CATALOG_VIEW')")
    @Operation(summary = "Consultar grupo de adicionais")
    public AddonGroupResponse get(@PathVariable UUID id) {
        return addonGroupService.get(id);
    }

    @PostMapping
    @PreAuthorize("hasAuthority('CATALOG_MANAGE')")
    @Operation(summary = "Cadastrar grupo de adicionais")
    public ResponseEntity<AddonGroupResponse> create(@Valid @RequestBody AddonGroupRequest request) {
        AddonGroupResponse created = addonGroupService.create(request);
        return ResponseEntity.created(URI.create("/api/v1/catalog/addon-groups/" + created.id())).body(created);
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasAuthority('CATALOG_MANAGE')")
    @Operation(summary = "Atualizar grupo de adicionais", description = "A lista de opções substitui a atual: "
            + "opções com id são atualizadas, sem id são incluídas e as ausentes são removidas.")
    public AddonGroupResponse update(@PathVariable UUID id, @Valid @RequestBody AddonGroupRequest request) {
        return addonGroupService.update(id, request);
    }

    @PostMapping("/{id}/activate")
    @PreAuthorize("hasAuthority('CATALOG_MANAGE')")
    @Operation(summary = "Ativar grupo de adicionais")
    public AddonGroupResponse activate(@PathVariable UUID id) {
        return addonGroupService.activate(id);
    }

    @PostMapping("/{id}/deactivate")
    @PreAuthorize("hasAuthority('CATALOG_MANAGE')")
    @Operation(summary = "Desativar grupo de adicionais", description = "O grupo deixa de ser oferecido na venda.")
    public AddonGroupResponse deactivate(@PathVariable UUID id,
                                         @Valid @RequestBody(required = false) StatusChangeRequest request) {
        return addonGroupService.deactivate(id, request == null ? null : request.reason());
    }

    @DeleteMapping("/{id}")
    @PreAuthorize("hasAuthority('CATALOG_MANAGE')")
    @Operation(summary = "Excluir grupo de adicionais", description = "Somente grupos não usados em produtos.")
    public ResponseEntity<Void> delete(@PathVariable UUID id) {
        addonGroupService.delete(id);
        return ResponseEntity.noContent().build();
    }
}
