package com.slsmart.sales.controller;

import com.slsmart.sales.dto.SaleResponse;
import com.slsmart.sales.service.SaleService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.util.UUID;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/payments")
@Tag(name = "Pagamentos", description = "Confirmação de PIX pelo operador (nunca pelo frontend)")
public class PaymentController {

    private final SaleService service;

    public PaymentController(SaleService service) {
        this.service = service;
    }

    @PostMapping("/{id}/confirm")
    @PreAuthorize("hasAuthority('PDV_ACCESS')")
    @Operation(summary = "Confirmar PIX", description = "Somente operador autenticado. O frontend não marca como pago.")
    public SaleResponse confirm(@PathVariable UUID id) {
        return service.confirmPayment(id);
    }
}
