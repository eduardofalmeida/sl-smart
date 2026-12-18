package com.slsmart.dining.controller;

import com.slsmart.dining.domain.TabStatus;
import com.slsmart.dining.dto.CloseTabRequest;
import com.slsmart.dining.dto.MergeTabRequest;
import com.slsmart.dining.dto.MoveTabItemsRequest;
import com.slsmart.dining.dto.OpenTabRequest;
import com.slsmart.dining.dto.SendToKitchenRequest;
import com.slsmart.dining.dto.SplitTabRequest;
import com.slsmart.dining.dto.TabCustomerRequest;
import com.slsmart.dining.dto.TabServiceFeeRequest;
import com.slsmart.dining.dto.TabItemRequest;
import com.slsmart.dining.dto.TabResponse;
import com.slsmart.dining.dto.TransferTabRequest;
import com.slsmart.dining.dto.UpdateTabItemRequest;
import com.slsmart.dining.dto.UpdateTabRequest;
import com.slsmart.dining.service.TabService;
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
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/tabs")
@Tag(name = "Comandas", description = "Abertura, lançamento, envio à cozinha, divisão e fechamento")
@PreAuthorize("hasAuthority('TAB_MANAGE')")
public class TabController {

    private final TabService service;

    public TabController(TabService service) {
        this.service = service;
    }

    @GetMapping
    @Operation(summary = "Listar comandas da loja")
    public PageResponse<TabResponse> list(@RequestParam(required = false) TabStatus status,
                                          @ParameterObject Pageable pageable) {
        return service.list(status, pageable);
    }

    @GetMapping("/{id}")
    @Operation(summary = "Consultar comanda")
    public TabResponse get(@PathVariable UUID id) {
        return service.get(id);
    }

    @PostMapping
    @Operation(summary = "Abrir comanda")
    public ResponseEntity<TabResponse> open(@Valid @RequestBody OpenTabRequest request) {
        TabResponse created = service.open(request);
        return ResponseEntity.created(URI.create("/api/v1/tabs/" + created.id())).body(created);
    }

    @PutMapping("/{id}")
    @Operation(summary = "Atualizar observações, pessoas e documento")
    public TabResponse update(@PathVariable UUID id, @Valid @RequestBody UpdateTabRequest request) {
        return service.update(id, request);
    }

    @PutMapping("/{id}/customer")
    @Operation(summary = "Vincula ou desvincula o cliente cadastrado da comanda")
    public TabResponse linkCustomer(@PathVariable UUID id, @Valid @RequestBody TabCustomerRequest request) {
        return service.linkCustomer(id, request);
    }

    @PutMapping("/{id}/service-fee")
    @Operation(summary = "Remove ou reativa a taxa de serviço da comanda (motivo obrigatório)")
    public TabResponse serviceFee(@PathVariable UUID id, @Valid @RequestBody TabServiceFeeRequest request) {
        return service.setServiceFee(id, request);
    }

    @PostMapping("/{id}/items")
    @Operation(summary = "Lançar item")
    public TabResponse addItem(@PathVariable UUID id, @Valid @RequestBody TabItemRequest request) {
        return service.addItem(id, request);
    }

    @PutMapping("/{id}/items/{itemId}")
    @Operation(summary = "Alterar quantidade ou observação; após envio gera alerta no KDS")
    public TabResponse updateItem(@PathVariable UUID id, @PathVariable UUID itemId,
                                  @Valid @RequestBody UpdateTabItemRequest request) {
        return service.updateItem(id, itemId, request);
    }

    @PostMapping("/{id}/items/{itemId}/cancel")
    @Operation(summary = "Cancelar item")
    public TabResponse cancelItem(@PathVariable UUID id, @PathVariable UUID itemId) {
        return service.cancelItem(id, itemId);
    }

    @PostMapping("/{id}/send")
    @Operation(summary = "Enviar itens selecionados à cozinha")
    public TabResponse send(@PathVariable UUID id, @Valid @RequestBody SendToKitchenRequest request) {
        return service.sendToKitchen(id, request);
    }

    @PostMapping("/{id}/check")
    @Operation(summary = "Emitir pré-conta")
    public TabResponse check(@PathVariable UUID id) {
        return service.requestCheck(id);
    }

    @PostMapping("/{id}/resume")
    @Operation(summary = "Voltar da pré-conta para atendimento")
    public TabResponse resume(@PathVariable UUID id) {
        return service.resume(id);
    }

    @PostMapping("/{id}/transfer")
    @Operation(summary = "Transferir comanda de mesa")
    public TabResponse transfer(@PathVariable UUID id, @Valid @RequestBody TransferTabRequest request) {
        return service.transfer(id, request);
    }

    @PostMapping("/{id}/merge")
    @Operation(summary = "Unir outra comanda nesta")
    public TabResponse merge(@PathVariable UUID id, @Valid @RequestBody MergeTabRequest request) {
        return service.merge(id, request);
    }

    @PostMapping("/{id}/items/move")
    @Operation(summary = "Mover itens para outra comanda aberta")
    public TabResponse moveItems(@PathVariable UUID id, @Valid @RequestBody MoveTabItemsRequest request) {
        return service.moveItems(id, request);
    }

    @PostMapping("/{id}/split")
    @Operation(summary = "Separar itens em nova comanda")
    public TabResponse split(@PathVariable UUID id, @Valid @RequestBody SplitTabRequest request) {
        return service.split(id, request);
    }

    @PostMapping("/{id}/close")
    @Operation(summary = "Faturar itens (total ou parcial) gerando venda, estoque e caixa")
    public TabResponse close(@PathVariable UUID id, @Valid @RequestBody CloseTabRequest request,
                             @RequestHeader(value = "Idempotency-Key", required = false) String idempotencyKey) {
        return service.close(id, request, idempotencyKey);
    }

    @PostMapping("/{id}/cancel")
    @Operation(summary = "Cancelar comanda aberta")
    public TabResponse cancel(@PathVariable UUID id) {
        return service.cancel(id);
    }
}
