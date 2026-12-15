package com.slsmart.sales.controller;

import com.slsmart.sales.dto.PaymentMethodRequest;
import com.slsmart.sales.dto.PaymentMethodResponse;
import com.slsmart.sales.service.PaymentMethodService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.net.URI;
import java.util.List;
import java.util.UUID;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/payment-methods")
@Tag(name = "Formas de pagamento", description = "Cadastro da empresa; listagem também usada pelo PDV")
public class PaymentMethodController {

    private final PaymentMethodService service;

    public PaymentMethodController(PaymentMethodService service) {
        this.service = service;
    }

    @GetMapping
    @PreAuthorize("hasAnyAuthority('PDV_ACCESS', 'SETTINGS_MANAGE', 'CASHIER_OPEN', 'TAB_MANAGE')")
    @Operation(summary = "Listar formas de pagamento", description = "Na primeira consulta da empresa, cria as formas padrão.")
    public List<PaymentMethodResponse> list() {
        return service.list();
    }

    @PostMapping
    @PreAuthorize("hasAuthority('SETTINGS_MANAGE')")
    @Operation(summary = "Cadastrar forma de pagamento")
    public ResponseEntity<PaymentMethodResponse> create(@Valid @RequestBody PaymentMethodRequest request) {
        PaymentMethodResponse created = service.create(request);
        return ResponseEntity.created(URI.create("/api/v1/payment-methods/" + created.id())).body(created);
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasAuthority('SETTINGS_MANAGE')")
    @Operation(summary = "Atualizar forma de pagamento")
    public PaymentMethodResponse update(@PathVariable UUID id, @Valid @RequestBody PaymentMethodRequest request) {
        return service.update(id, request);
    }

    @PostMapping("/{id}/activate")
    @PreAuthorize("hasAuthority('SETTINGS_MANAGE')")
    @Operation(summary = "Ativar forma de pagamento")
    public PaymentMethodResponse activate(@PathVariable UUID id) {
        return service.activate(id);
    }

    @PostMapping("/{id}/deactivate")
    @PreAuthorize("hasAuthority('SETTINGS_MANAGE')")
    @Operation(summary = "Desativar forma de pagamento")
    public PaymentMethodResponse deactivate(@PathVariable UUID id) {
        return service.deactivate(id);
    }
}
