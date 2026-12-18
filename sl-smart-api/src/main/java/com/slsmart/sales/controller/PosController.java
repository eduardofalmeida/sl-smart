package com.slsmart.sales.controller;

import com.slsmart.sales.dto.FavoriteRequest;
import com.slsmart.sales.dto.PosContextResponse;
import com.slsmart.sales.dto.PosItemResponse;
import com.slsmart.sales.service.PosService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.util.List;
import java.util.UUID;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/pos")
@Tag(name = "PDV", description = "Contexto do operador, item com adicionais e favoritos")
public class PosController {

    private final PosService service;

    public PosController(PosService service) {
        this.service = service;
    }

    @GetMapping("/context")
    @PreAuthorize("hasAuthority('PDV_ACCESS')")
    @Operation(summary = "Contexto do PDV", description = "Sessão atual, formas de pagamento, categorias e favoritos.")
    public PosContextResponse context() {
        return service.context();
    }

    @GetMapping("/categories")
    @PreAuthorize("hasAnyAuthority('PDV_ACCESS', 'TAB_MANAGE')")
    @Operation(summary = "Categorias da venda",
            description = "Categorias ativas para filtrar o cardápio no PDV, na comanda e no quiosque.")
    public List<PosContextResponse.Category> categories() {
        return service.categories();
    }

    @GetMapping("/items/{variantId}")
    @PreAuthorize("hasAnyAuthority('PDV_ACCESS', 'TAB_MANAGE')")
    @Operation(summary = "Item vendável com adicionais")
    public PosItemResponse item(@PathVariable UUID variantId) {
        return service.item(variantId);
    }

    @PostMapping("/favorites")
    @PreAuthorize("hasAuthority('PDV_ACCESS')")
    @Operation(summary = "Marcar favorito")
    public List<UUID> addFavorite(@Valid @RequestBody FavoriteRequest request) {
        return service.addFavorite(request);
    }

    @DeleteMapping("/favorites/{variantId}")
    @PreAuthorize("hasAuthority('PDV_ACCESS')")
    @Operation(summary = "Remover favorito")
    public List<UUID> removeFavorite(@PathVariable UUID variantId) {
        return service.removeFavorite(variantId);
    }
}
