package com.slsmart.customers.controller;

import com.slsmart.customers.dto.CampaignRequest;
import com.slsmart.customers.dto.CampaignResponse;
import com.slsmart.customers.service.CampaignService;
import com.slsmart.shared.web.PageResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.net.URI;
import java.util.UUID;
import org.springdoc.core.annotations.ParameterObject;
import org.springframework.data.domain.Pageable;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/campaigns")
@Tag(name = "Clientes — campanhas", description = "Campanhas apenas para clientes com consentimento")
public class CampaignController {

    private final CampaignService service;

    public CampaignController(CampaignService service) {
        this.service = service;
    }

    @GetMapping
    @PreAuthorize("hasAuthority('CUSTOMERS_MANAGE')")
    public PageResponse<CampaignResponse> list(@ParameterObject Pageable pageable) {
        return service.list(pageable);
    }

    @PostMapping
    @PreAuthorize("hasAuthority('CUSTOMERS_MANAGE')")
    public ResponseEntity<CampaignResponse> create(@Valid @RequestBody CampaignRequest request) {
        CampaignResponse created = service.create(request);
        return ResponseEntity.created(URI.create("/api/v1/campaigns/" + created.id())).body(created);
    }

    @PostMapping("/{id}/send")
    @PreAuthorize("hasAuthority('CUSTOMERS_MANAGE')")
    public CampaignResponse send(@PathVariable UUID id) {
        return service.send(id);
    }
}
