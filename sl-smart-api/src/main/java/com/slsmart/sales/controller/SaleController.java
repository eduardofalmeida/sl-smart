package com.slsmart.sales.controller;

import com.slsmart.sales.domain.SaleStatus;
import com.slsmart.sales.dto.CancelSaleRequest;
import com.slsmart.sales.dto.PaySaleRequest;
import com.slsmart.sales.dto.SaleRequest;
import com.slsmart.sales.dto.SaleResponse;
import com.slsmart.sales.service.SaleService;
import com.slsmart.shared.web.PageResponse;
import io.swagger.v3.oas.annotations.Operation;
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
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/sales")
@Tag(name = "Vendas", description = "PDV: venda direta, suspensa, pagamento misto, PIX e cancelamento")
public class SaleController {

    private final SaleService service;

    public SaleController(SaleService service) {
        this.service = service;
    }

    @GetMapping
    @PreAuthorize("hasAuthority('PDV_ACCESS')")
    @Operation(summary = "Listar vendas da loja")
    public PageResponse<SaleResponse> list(@RequestParam(required = false) SaleStatus status,
                                           @RequestParam(required = false) UUID sessionId,
                                           @ParameterObject Pageable pageable) {
        return service.list(status, sessionId, pageable);
    }

    @GetMapping("/{id}")
    @PreAuthorize("hasAuthority('PDV_ACCESS')")
    @Operation(summary = "Consultar venda")
    public SaleResponse get(@PathVariable UUID id) {
        return service.get(id);
    }

    @PostMapping
    @PreAuthorize("hasAuthority('PDV_ACCESS')")
    @Operation(summary = "Registrar venda", description = "Sem pagamentos: suspensa. Com pagamentos: conclui "
            + "(ou aguarda PIX). Preços vêm do catálogo. Header Idempotency-Key obrigatório.")
    public ResponseEntity<SaleResponse> create(@RequestHeader(value = "Idempotency-Key", required = false) String key,
                                               @Valid @RequestBody SaleRequest request) {
        SaleResponse created = service.create(request, key);
        return ResponseEntity.created(URI.create("/api/v1/sales/" + created.id())).body(created);
    }

    @PostMapping("/{id}/pay")
    @PreAuthorize("hasAuthority('PDV_ACCESS')")
    @Operation(summary = "Pagar venda suspensa", description = "Header Idempotency-Key obrigatório.")
    public SaleResponse pay(@PathVariable UUID id,
                            @RequestHeader(value = "Idempotency-Key", required = false) String key,
                            @Valid @RequestBody PaySaleRequest request) {
        return service.pay(id, request, key);
    }

    @PostMapping("/{id}/cancel")
    @PreAuthorize("hasAuthority('PDV_ACCESS')")
    @Operation(summary = "Cancelar venda", description = "Venda concluída exige PDV_CANCEL_ITEM. Estoque e dinheiro são revertidos.")
    public SaleResponse cancel(@PathVariable UUID id, @Valid @RequestBody CancelSaleRequest request) {
        return service.cancel(id, request);
    }
}
