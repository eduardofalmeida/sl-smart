package com.slsmart.marketplace.controller;

import com.slsmart.marketplace.dto.MarketplaceIngestRequest;
import com.slsmart.marketplace.dto.MarketplaceIngestResponse;
import com.slsmart.marketplace.service.MarketplaceIngestService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/marketplace")
@Tag(name = "Marketplace", description = "Ingestão de pedidos de canais externos (stub)")
public class MarketplaceController {

    private final MarketplaceIngestService ingest;

    public MarketplaceController(MarketplaceIngestService ingest) {
        this.ingest = ingest;
    }

    @PostMapping("/orders/ingest")
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasAuthority('DELIVERY_MANAGE')")
    @Operation(summary = "Importar pedido externo na loja ativa")
    public MarketplaceIngestResponse ingest(@Valid @RequestBody MarketplaceIngestRequest request) {
        return ingest.ingestAuthenticated(request);
    }
}
