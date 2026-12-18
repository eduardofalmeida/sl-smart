package com.slsmart.inventory.controller;

import com.slsmart.inventory.dto.VariantSupplierRequest;
import com.slsmart.inventory.dto.VariantSupplierResponse;
import com.slsmart.inventory.service.VariantSupplierService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.util.List;
import java.util.UUID;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/stock/variants/{variantId}/suppliers")
@Tag(name = "Compras — fornecedores do produto", description = "Vínculo da variação com fornecedores (D-127)")
public class VariantSupplierController {

    private final VariantSupplierService service;

    public VariantSupplierController(VariantSupplierService service) {
        this.service = service;
    }

    @GetMapping
    @PreAuthorize("hasAuthority('INVENTORY_VIEW')")
    @Operation(summary = "Fornecedores da variação, preferido primeiro, com último custo")
    public List<VariantSupplierResponse> list(@PathVariable UUID variantId) {
        return service.list(variantId);
    }

    @PutMapping
    @PreAuthorize("hasAuthority('INVENTORY_ADJUST')")
    @Operation(summary = "Substituir os fornecedores da variação")
    public List<VariantSupplierResponse> replace(@PathVariable UUID variantId,
                                                 @Valid @RequestBody VariantSupplierRequest request) {
        return service.replace(variantId, request);
    }
}
