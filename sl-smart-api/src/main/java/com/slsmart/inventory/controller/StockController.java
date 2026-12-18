package com.slsmart.inventory.controller;

import com.slsmart.inventory.domain.StockReason;
import com.slsmart.inventory.dto.BalanceResponse;
import com.slsmart.inventory.dto.MovementRequest;
import com.slsmart.inventory.dto.MovementResponse;
import com.slsmart.inventory.dto.StockAlertResponse;
import com.slsmart.inventory.dto.StockSettingsRequest;
import com.slsmart.inventory.dto.StockSettingsResponse;
import com.slsmart.inventory.service.StockMovementService;
import com.slsmart.inventory.service.StockQueryService;
import com.slsmart.inventory.service.StockSettingsService;
import com.slsmart.shared.web.PageResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Size;
import java.net.URI;
import java.util.UUID;
import org.springdoc.core.annotations.ParameterObject;
import org.springframework.data.domain.Pageable;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/stock")
@Tag(name = "Estoque", description = "Saldos, alertas e movimentações da loja ativa (X-Store-Id)")
public class StockController {

    private final StockQueryService queries;
    private final StockMovementService movements;
    private final StockSettingsService settings;

    public StockController(StockQueryService queries, StockMovementService movements, StockSettingsService settings) {
        this.settings = settings;
        this.queries = queries;
        this.movements = movements;
    }

    @GetMapping("/balances")
    @PreAuthorize("hasAuthority('INVENTORY_VIEW')")
    @Operation(summary = "Saldos da loja", description = "Variações com controle de estoque, inclusive saldo zero.")
    public PageResponse<BalanceResponse> balances(@RequestParam(required = false) @Size(max = 120) String search,
                                                  @RequestParam(defaultValue = "false") boolean alertsOnly,
                                                  @ParameterObject Pageable pageable) {
        return queries.listBalances(search, alertsOnly, pageable);
    }

    @GetMapping("/alerts")
    @PreAuthorize("hasAuthority('INVENTORY_VIEW')")
    @Operation(summary = "Alertas", description = "Abaixo do mínimo e lotes vencidos ou a vencer em 7 dias.")
    public StockAlertResponse alerts() {
        return queries.alerts();
    }

    @GetMapping("/movements")
    @PreAuthorize("hasAuthority('INVENTORY_VIEW')")
    @Operation(summary = "Histórico de movimentações")
    public PageResponse<MovementResponse> movements(@RequestParam(required = false) UUID variantId,
                                                    @RequestParam(required = false) StockReason reason,
                                                    @ParameterObject Pageable pageable) {
        return movements.list(variantId, reason, pageable);
    }

    @PostMapping("/movements")
    @PreAuthorize("hasAuthority('INVENTORY_ADJUST')")
    @Operation(summary = "Lançar movimentação", description = "Quantidade sempre positiva. Motivos manuais: "
            + "PURCHASE, BONUS, ADJUSTMENT_IN, LOSS, CONSUMPTION, ADJUSTMENT_OUT.")
    public ResponseEntity<MovementResponse> move(@Valid @RequestBody MovementRequest request) {
        MovementResponse created = movements.create(request);
        return ResponseEntity.created(URI.create("/api/v1/stock/movements/" + created.id())).body(created);
    }

    @GetMapping("/settings")
    @PreAuthorize("hasAuthority('INVENTORY_VIEW')")
    @Operation(summary = "Regra da loja para venda com insumo insuficiente")
    public StockSettingsResponse settings() {
        return settings.get();
    }

    @PutMapping("/settings")
    @PreAuthorize("hasAuthority('SETTINGS_MANAGE')")
    @Operation(summary = "Alterar a regra de insumo insuficiente (avisar, bloquear ou ignorar)")
    public StockSettingsResponse updateSettings(@Valid @RequestBody StockSettingsRequest request) {
        return settings.update(request);
    }
}
