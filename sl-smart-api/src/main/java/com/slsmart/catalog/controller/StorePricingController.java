package com.slsmart.catalog.controller;

import com.slsmart.catalog.dto.ProductFilter;
import com.slsmart.catalog.dto.StoreItem;
import com.slsmart.catalog.dto.StorePriceRow;
import com.slsmart.catalog.dto.StorePriceUpdateRequest;
import com.slsmart.catalog.service.StorePricingService;
import com.slsmart.shared.web.PageResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Size;
import java.time.Instant;
import java.util.UUID;
import org.springdoc.core.annotations.ParameterObject;
import org.springframework.data.domain.Pageable;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/catalog")
@Tag(name = "Catálogo — preços por loja", description = "Preços próprios, disponibilidade e consulta de itens com o "
        + "preço vigente. Todas as operações usam a loja do cabeçalho X-Store-Id.")
public class StorePricingController {

    private final StorePricingService pricingService;

    public StorePricingController(StorePricingService pricingService) {
        this.pricingService = pricingService;
    }

    @GetMapping("/store-prices")
    @PreAuthorize("hasAuthority('PRICES_MANAGE')")
    @Operation(summary = "Listar preços da loja", description = "Produtos vendáveis com preço base, preço da loja e "
            + "disponibilidade. Ordenação: name.")
    public PageResponse<StorePriceRow> list(@Valid @ParameterObject ProductFilter filter,
                                            @ParameterObject Pageable pageable) {
        return pricingService.list(filter, pageable);
    }

    @PutMapping("/store-prices")
    @PreAuthorize("hasAuthority('PRICES_MANAGE')")
    @Operation(summary = "Alterar preços e disponibilidade da loja", description = "Preço vazio volta ao preço base. "
            + "Produtos indisponíveis deixam de aparecer na venda desta loja.")
    public ResponseEntity<Void> update(@Valid @RequestBody StorePriceUpdateRequest request) {
        pricingService.update(request);
        return ResponseEntity.noContent().build();
    }

    @GetMapping("/store-items")
    @PreAuthorize("hasAnyAuthority('CATALOG_VIEW', 'PDV_ACCESS', 'TAB_MANAGE')")
    @Operation(summary = "Consultar itens da loja", description = "Itens vendáveis com o preço vigente (preço da loja e "
            + "a melhor promoção válida no horário local). A busca aceita nome, código interno ou código de barras.")
    public PageResponse<StoreItem> items(
            @RequestParam(required = false) @Size(max = 120) String search,
            @RequestParam(required = false) UUID categoryId,
            @Parameter(description = "Momento da consulta (ISO-8601); padrão: agora.")
            @RequestParam(required = false) Instant at,
            @ParameterObject Pageable pageable) {
        return pricingService.items(search, categoryId, at, pageable);
    }
}
