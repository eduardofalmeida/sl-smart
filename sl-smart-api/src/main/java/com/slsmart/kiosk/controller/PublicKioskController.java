package com.slsmart.kiosk.controller;

import com.slsmart.dining.dto.PublicTableOrderRequest;
import com.slsmart.kiosk.dto.KioskDtos;
import com.slsmart.kiosk.service.PublicKioskService;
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
@RequestMapping("/api/v1/public/kiosk/{token}")
@Tag(name = "Totem público", description = "Cardápio e pedido pelo link do dispositivo, sem login (D-129)")
public class PublicKioskController {

    private final PublicKioskService kiosk;

    public PublicKioskController(PublicKioskService kiosk) {
        this.kiosk = kiosk;
    }

    @GetMapping
    @Operation(summary = "Cardápio do totem")
    public KioskDtos.Menu menu(@PathVariable String token) {
        return kiosk.menu(token);
    }

    @PostMapping("/orders")
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Fazer pedido no totem", description = "Header Idempotency-Key obrigatório. Paga no caixa.")
    public KioskDtos.OrderPlaced order(@PathVariable String token,
                                       @RequestHeader(value = "Idempotency-Key", required = false) String key,
                                       @Valid @RequestBody PublicTableOrderRequest request) {
        return kiosk.order(token, request, key);
    }
}
