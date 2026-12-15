package com.slsmart.inventory.controller;

import com.slsmart.inventory.domain.TransferStatus;
import com.slsmart.inventory.dto.TransferRequest;
import com.slsmart.inventory.dto.TransferResponse;
import com.slsmart.inventory.service.StockTransferService;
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
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/stock/transfers")
@Tag(name = "Estoque — transferências", description = "Origem desconta na criação; destino credita no recebimento")
public class StockTransferController {

    private final StockTransferService service;

    public StockTransferController(StockTransferService service) {
        this.service = service;
    }

    @GetMapping
    @PreAuthorize("hasAuthority('INVENTORY_VIEW')")
    @Operation(summary = "Listar transferências da loja (origem ou destino)")
    public PageResponse<TransferResponse> list(@RequestParam(required = false) TransferStatus status,
                                               @ParameterObject Pageable pageable) {
        return service.list(status, pageable);
    }

    @GetMapping("/{id}")
    @PreAuthorize("hasAuthority('INVENTORY_VIEW')")
    @Operation(summary = "Consultar transferência")
    public TransferResponse get(@PathVariable UUID id) {
        return service.get(id);
    }

    @PostMapping
    @PreAuthorize("hasAuthority('INVENTORY_ADJUST')")
    @Operation(summary = "Criar transferência", description = "X-Store-Id é a origem. Desconta o saldo imediatamente.")
    public ResponseEntity<TransferResponse> create(@Valid @RequestBody TransferRequest request) {
        TransferResponse created = service.create(request);
        return ResponseEntity.created(URI.create("/api/v1/stock/transfers/" + created.id())).body(created);
    }

    @PostMapping("/{id}/receive")
    @PreAuthorize("hasAuthority('INVENTORY_ADJUST')")
    @Operation(summary = "Receber transferência", description = "X-Store-Id deve ser a loja de destino.")
    public TransferResponse receive(@PathVariable UUID id) {
        return service.receive(id);
    }

    @PostMapping("/{id}/cancel")
    @PreAuthorize("hasAuthority('INVENTORY_ADJUST')")
    @Operation(summary = "Cancelar transferência em trânsito", description = "X-Store-Id deve ser a origem.")
    public TransferResponse cancel(@PathVariable UUID id) {
        return service.cancel(id);
    }
}
