package com.slsmart.identity.controller;

import com.slsmart.identity.dto.PermissionResponse;
import com.slsmart.identity.dto.RoleResponse;
import com.slsmart.identity.service.AccessCatalogService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.util.List;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/access")
@Tag(name = "Papéis e permissões", description = "Catálogo de papéis (perfis prontos) e permissões granulares")
@PreAuthorize("hasAuthority('USERS_MANAGE')")
public class AccessCatalogController {

    private final AccessCatalogService catalog;

    public AccessCatalogController(AccessCatalogService catalog) {
        this.catalog = catalog;
    }

    @GetMapping("/roles")
    @Operation(summary = "Listar papéis com suas permissões padrão")
    public List<RoleResponse> roles() {
        return catalog.roles();
    }

    @GetMapping("/permissions")
    @Operation(summary = "Listar permissões")
    public List<PermissionResponse> permissions() {
        return catalog.permissions();
    }
}
