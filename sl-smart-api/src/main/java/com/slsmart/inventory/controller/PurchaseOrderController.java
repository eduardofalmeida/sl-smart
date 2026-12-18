package com.slsmart.inventory.controller;

import com.slsmart.inventory.domain.PurchaseStatus;
import com.slsmart.inventory.dto.PurchaseOrderRequest;
import com.slsmart.inventory.dto.PurchaseOrderResponse;
import com.slsmart.inventory.dto.PurchaseXmlPreviewResponse;
import com.slsmart.inventory.dto.ReceivePurchaseRequest;
import com.slsmart.inventory.dto.ReplenishmentDraftRequest;
import com.slsmart.inventory.dto.ReplenishmentDraftResponse;
import com.slsmart.inventory.service.PurchaseOrderService;
import com.slsmart.inventory.service.PurchaseXmlImportService;
import com.slsmart.inventory.service.ReplenishmentDraftService;
import com.slsmart.shared.web.PageResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.net.URI;
import java.util.UUID;
import org.springdoc.core.annotations.ParameterObject;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

@RestController
@RequestMapping("/api/v1/purchase-orders")
@Tag(name = "Compras — pedidos", description = "Pedidos da loja ativa; o recebimento gera entrada de estoque")
public class PurchaseOrderController {

    private final PurchaseOrderService service;
    private final PurchaseXmlImportService xmlImports;
    private final ReplenishmentDraftService replenishment;

    public PurchaseOrderController(PurchaseOrderService service, PurchaseXmlImportService xmlImports,
                                   ReplenishmentDraftService replenishment) {
        this.replenishment = replenishment;
        this.service = service;
        this.xmlImports = xmlImports;
    }

    @PostMapping("/replenishment")
    @PreAuthorize("hasAuthority('INVENTORY_ADJUST')")
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Gerar rascunhos pela reposição",
            description = "Um pedido em rascunho por fornecedor preferido, até o estoque-alvo. Não envia ao fornecedor.")
    public ReplenishmentDraftResponse replenishment(@Valid @RequestBody(required = false) ReplenishmentDraftRequest request) {
        return replenishment.create(request);
    }

    @PostMapping(value = "/import-xml", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @PreAuthorize("hasAuthority('INVENTORY_ADJUST')")
    @Operation(summary = "Importar XML de NF-e", description = "Pré-visualiza itens; com confirm=true cria pedido DRAFT.")
    public PurchaseXmlPreviewResponse importXml(@RequestParam("file") MultipartFile file,
                                                @RequestParam(defaultValue = "false") boolean confirm) {
        return xmlImports.importXml(file, confirm);
    }

    @GetMapping
    @PreAuthorize("hasAuthority('INVENTORY_VIEW')")
    public PageResponse<PurchaseOrderResponse> list(@RequestParam(required = false) PurchaseStatus status,
                                                    @ParameterObject Pageable pageable) {
        return service.list(status, pageable);
    }

    @GetMapping("/{id}")
    @PreAuthorize("hasAuthority('INVENTORY_VIEW')")
    public PurchaseOrderResponse get(@PathVariable UUID id) {
        return service.get(id);
    }

    @PostMapping
    @PreAuthorize("hasAuthority('INVENTORY_ADJUST')")
    public ResponseEntity<PurchaseOrderResponse> create(@Valid @RequestBody PurchaseOrderRequest request) {
        PurchaseOrderResponse created = service.create(request);
        return ResponseEntity.created(URI.create("/api/v1/purchase-orders/" + created.id())).body(created);
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasAuthority('INVENTORY_ADJUST')")
    public PurchaseOrderResponse update(@PathVariable UUID id, @Valid @RequestBody PurchaseOrderRequest request) {
        return service.update(id, request);
    }

    @PostMapping("/{id}/send")
    @PreAuthorize("hasAuthority('INVENTORY_ADJUST')")
    @Operation(summary = "Marcar pedido como enviado ao fornecedor")
    public PurchaseOrderResponse send(@PathVariable UUID id) {
        return service.send(id);
    }

    @PostMapping("/{id}/receive")
    @PreAuthorize("hasAuthority('INVENTORY_ADJUST')")
    @Operation(summary = "Receber itens", description = "Gera movimentações PURCHASE e atualiza o custo médio.")
    public PurchaseOrderResponse receive(@PathVariable UUID id, @Valid @RequestBody ReceivePurchaseRequest request) {
        return service.receive(id, request);
    }

    @PostMapping("/{id}/cancel")
    @PreAuthorize("hasAuthority('INVENTORY_ADJUST')")
    public PurchaseOrderResponse cancel(@PathVariable UUID id) {
        return service.cancel(id);
    }
}
