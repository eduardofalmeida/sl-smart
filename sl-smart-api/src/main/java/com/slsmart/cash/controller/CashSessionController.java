package com.slsmart.cash.controller;

import com.slsmart.cash.domain.CashSessionStatus;
import com.slsmart.cash.dto.CashAmountRequest;
import com.slsmart.cash.dto.CashSessionResponse;
import com.slsmart.cash.dto.CloseSessionRequest;
import com.slsmart.cash.dto.OpenSessionRequest;
import com.slsmart.cash.dto.ReopenSessionRequest;
import com.slsmart.cash.service.CashSessionService;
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
@RequestMapping("/api/v1/cash/sessions")
@Tag(name = "Caixa", description = "Abertura, sangria, suprimento, fechamento cego e reabertura")
public class CashSessionController {

    private final CashSessionService service;

    public CashSessionController(CashSessionService service) {
        this.service = service;
    }

    @GetMapping("/current")
    @PreAuthorize("hasAnyAuthority('CASHIER_OPEN', 'PDV_ACCESS', 'TAB_MANAGE')")
    @Operation(summary = "Sessão aberta do operador na loja", description = "O valor esperado do caixa não é "
            + "devolvido enquanto o turno estiver aberto (fechamento cego).")
    public CashSessionResponse current() {
        return service.current();
    }

    @GetMapping
    @PreAuthorize("hasAuthority('CASHIER_OPEN')")
    @Operation(summary = "Histórico de sessões da loja")
    public PageResponse<CashSessionResponse> list(@RequestParam(required = false) CashSessionStatus status,
                                                  @ParameterObject Pageable pageable) {
        return service.list(status, pageable);
    }

    @GetMapping("/{id}")
    @PreAuthorize("hasAuthority('CASHIER_OPEN')")
    @Operation(summary = "Consultar sessão")
    public CashSessionResponse get(@PathVariable UUID id) {
        return service.get(id);
    }

    @PostMapping
    @PreAuthorize("hasAuthority('CASHIER_OPEN')")
    @Operation(summary = "Abrir caixa")
    public ResponseEntity<CashSessionResponse> open(@Valid @RequestBody OpenSessionRequest request) {
        CashSessionResponse created = service.open(request);
        return ResponseEntity.created(URI.create("/api/v1/cash/sessions/" + created.id())).body(created);
    }

    @PostMapping("/{id}/supply")
    @PreAuthorize("hasAuthority('CASHIER_OPEN')")
    @Operation(summary = "Suprimento")
    public CashSessionResponse supply(@PathVariable UUID id, @Valid @RequestBody CashAmountRequest request) {
        return service.supply(id, request);
    }

    @PostMapping("/{id}/withdraw")
    @PreAuthorize("hasAuthority('CASHIER_WITHDRAW')")
    @Operation(summary = "Sangria")
    public CashSessionResponse withdraw(@PathVariable UUID id, @Valid @RequestBody CashAmountRequest request) {
        return service.withdraw(id, request);
    }

    @PostMapping("/{id}/close")
    @PreAuthorize("hasAuthority('CASHIER_OPEN')")
    @Operation(summary = "Fechamento cego", description = "Envie o valor contado. O servidor calcula o esperado e a diferença.")
    public CashSessionResponse close(@PathVariable UUID id, @Valid @RequestBody CloseSessionRequest request) {
        return service.close(id, request);
    }

    @PostMapping("/{id}/reopen")
    @PreAuthorize("hasAnyRole('OWNER', 'MANAGER')")
    @Operation(summary = "Reabrir sessão fechada")
    public CashSessionResponse reopen(@PathVariable UUID id, @Valid @RequestBody ReopenSessionRequest request) {
        return service.reopen(id, request);
    }
}
