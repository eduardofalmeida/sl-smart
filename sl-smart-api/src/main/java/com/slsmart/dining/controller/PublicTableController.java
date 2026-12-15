package com.slsmart.dining.controller;

import com.slsmart.dining.dto.PublicTableOrderRequest;
import com.slsmart.dining.dto.PublicTableResponse;
import com.slsmart.dining.dto.TabResponse;
import com.slsmart.dining.service.PublicTableService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/public/tables")
@Tag(name = "Cardápio QR da mesa", description = "Consulta e pedido sem autenticação, pelo token da mesa")
public class PublicTableController {

    private final PublicTableService tables;

    public PublicTableController(PublicTableService tables) {
        this.tables = tables;
    }

    @GetMapping("/{token}")
    @Operation(summary = "Cardápio da mesa")
    public PublicTableResponse get(@PathVariable String token) {
        return tables.get(token);
    }

    @PostMapping("/{token}/orders")
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Lançar itens na comanda da mesa", description = "Header Idempotency-Key obrigatório.")
    public TabResponse order(@PathVariable String token,
                             @RequestHeader(value = "Idempotency-Key", required = false) String key,
                             @Valid @RequestBody PublicTableOrderRequest request) {
        return tables.order(token, request, key);
    }
}
