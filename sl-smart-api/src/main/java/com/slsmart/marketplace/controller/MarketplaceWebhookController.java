package com.slsmart.marketplace.controller;

import com.slsmart.marketplace.dto.MarketplaceIngestRequest;
import com.slsmart.marketplace.dto.MarketplaceIngestResponse;
import com.slsmart.marketplace.service.MarketplaceIngestService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/public/webhooks/marketplace")
@Tag(name = "Webhooks marketplace", description = "Ingestão pública por slug da loja")
public class MarketplaceWebhookController {

    private final MarketplaceIngestService ingest;

    public MarketplaceWebhookController(MarketplaceIngestService ingest) {
        this.ingest = ingest;
    }

    @PostMapping("/{slug}/stub")
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Importar pedido stub", description = "Header X-Webhook-Secret obrigatório.")
    public MarketplaceIngestResponse stub(@PathVariable String slug,
                                          @RequestHeader(value = "X-Webhook-Secret", required = false) String secret,
                                          @Valid @RequestBody MarketplaceIngestRequest request) {
        return ingest.ingestPublic(secret, slug, request);
    }
}
