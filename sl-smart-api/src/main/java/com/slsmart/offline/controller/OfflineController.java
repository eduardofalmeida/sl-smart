package com.slsmart.offline.controller;

import com.slsmart.offline.dto.OfflineSnapshot;
import com.slsmart.offline.service.OfflineCatalogService;
import com.slsmart.offline.service.OfflineSyncService;
import com.slsmart.sales.dto.SaleRequest;
import com.slsmart.sales.dto.SaleResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/offline")
@Tag(name = "Offline", description = "Catálogo sincronizado e fila de vendas do PDV")
public class OfflineController {

    private final OfflineCatalogService catalog;
    private final OfflineSyncService sync;

    public OfflineController(OfflineCatalogService catalog, OfflineSyncService sync) {
        this.catalog = catalog;
        this.sync = sync;
    }

    @GetMapping("/snapshot")
    @PreAuthorize("hasAuthority('PDV_ACCESS')")
    @Operation(summary = "Catálogo e formas de pagamento para o PDV offline")
    public OfflineSnapshot snapshot() {
        return catalog.snapshot();
    }

    @PostMapping("/sales")
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasAuthority('PDV_ACCESS')")
    @Operation(summary = "Sincronizar venda offline", description = "Idempotency-Key obrigatório; só meios sem autorização externa.")
    public SaleResponse sale(@RequestHeader(value = "Idempotency-Key", required = false) String key,
                             @Valid @RequestBody SaleRequest request) {
        return sync.syncSale(request, key);
    }
}
