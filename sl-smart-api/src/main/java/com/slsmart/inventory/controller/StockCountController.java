package com.slsmart.inventory.controller;

import com.slsmart.inventory.domain.CountStatus;
import com.slsmart.inventory.dto.CountRequest;
import com.slsmart.inventory.dto.CountResponse;
import com.slsmart.inventory.service.StockCountService;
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
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/stock/counts")
@Tag(name = "Estoque — inventário", description = "Contagem física; aplicar gera movimentações de ajuste")
public class StockCountController {

    private final StockCountService service;

    public StockCountController(StockCountService service) {
        this.service = service;
    }

    @GetMapping
    @PreAuthorize("hasAuthority('INVENTORY_VIEW')")
    public PageResponse<CountResponse> list(@RequestParam(required = false) CountStatus status,
                                            @ParameterObject Pageable pageable) {
        return service.list(status, pageable);
    }

    @GetMapping("/{id}")
    @PreAuthorize("hasAuthority('INVENTORY_VIEW')")
    public CountResponse get(@PathVariable UUID id) {
        return service.get(id);
    }

    @PostMapping
    @PreAuthorize("hasAuthority('INVENTORY_ADJUST')")
    public ResponseEntity<CountResponse> create(@Valid @RequestBody CountRequest request) {
        CountResponse created = service.create(request);
        return ResponseEntity.created(URI.create("/api/v1/stock/counts/" + created.id())).body(created);
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasAuthority('INVENTORY_ADJUST')")
    public CountResponse update(@PathVariable UUID id, @Valid @RequestBody CountRequest request) {
        return service.update(id, request);
    }

    @PostMapping("/{id}/apply")
    @PreAuthorize("hasAuthority('INVENTORY_ADJUST')")
    @Operation(summary = "Aplicar inventário", description = "Ajusta o saldo da loja pela quantidade contada.")
    public CountResponse apply(@PathVariable UUID id) {
        return service.apply(id);
    }

    @PostMapping("/{id}/cancel")
    @PreAuthorize("hasAuthority('INVENTORY_ADJUST')")
    public CountResponse cancel(@PathVariable UUID id) {
        return service.cancel(id);
    }
}
