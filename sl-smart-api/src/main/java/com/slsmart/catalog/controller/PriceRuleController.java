package com.slsmart.catalog.controller;

import com.slsmart.catalog.dto.PriceRuleFilter;
import com.slsmart.catalog.dto.PriceRuleRequest;
import com.slsmart.catalog.dto.PriceRuleResponse;
import com.slsmart.catalog.service.PriceRuleService;
import com.slsmart.shared.dto.StatusChangeRequest;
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
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/catalog/price-rules")
@Tag(name = "Catálogo — promoções", description = "Promoções e happy hour por período, dias da semana e horário")
@PreAuthorize("hasAuthority('PRICES_MANAGE')")
public class PriceRuleController {

    private final PriceRuleService priceRuleService;

    public PriceRuleController(PriceRuleService priceRuleService) {
        this.priceRuleService = priceRuleService;
    }

    @GetMapping
    @Operation(summary = "Listar promoções", description = "Ordenação: name, createdAt, startDate.")
    public PageResponse<PriceRuleResponse> list(@Valid @ParameterObject PriceRuleFilter filter,
                                                @ParameterObject Pageable pageable) {
        return priceRuleService.list(filter, pageable);
    }

    @GetMapping("/{id}")
    @Operation(summary = "Consultar promoção")
    public PriceRuleResponse get(@PathVariable UUID id) {
        return priceRuleService.get(id);
    }

    @PostMapping
    @Operation(summary = "Cadastrar promoção", description = "Promoções não se acumulam: vale a de menor preço.")
    public ResponseEntity<PriceRuleResponse> create(@Valid @RequestBody PriceRuleRequest request) {
        PriceRuleResponse created = priceRuleService.create(request);
        return ResponseEntity.created(URI.create("/api/v1/catalog/price-rules/" + created.id())).body(created);
    }

    @PutMapping("/{id}")
    @Operation(summary = "Atualizar promoção")
    public PriceRuleResponse update(@PathVariable UUID id, @Valid @RequestBody PriceRuleRequest request) {
        return priceRuleService.update(id, request);
    }

    @PostMapping("/{id}/activate")
    @Operation(summary = "Ativar promoção")
    public PriceRuleResponse activate(@PathVariable UUID id) {
        return priceRuleService.activate(id);
    }

    @PostMapping("/{id}/deactivate")
    @Operation(summary = "Desativar promoção")
    public PriceRuleResponse deactivate(@PathVariable UUID id,
                                        @Valid @RequestBody(required = false) StatusChangeRequest request) {
        return priceRuleService.deactivate(id, request == null ? null : request.reason());
    }
}
