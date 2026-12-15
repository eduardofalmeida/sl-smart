package com.slsmart.catalog.controller;

import com.slsmart.catalog.domain.ProductType;
import com.slsmart.catalog.dto.ImageOrderRequest;
import com.slsmart.catalog.dto.ImageResponse;
import com.slsmart.catalog.dto.ProductFilter;
import com.slsmart.catalog.dto.ProductRequest;
import com.slsmart.catalog.dto.ProductResponse;
import com.slsmart.catalog.dto.ProductSummary;
import com.slsmart.catalog.dto.VariantOption;
import com.slsmart.catalog.service.ProductService;
import com.slsmart.shared.dto.StatusChangeRequest;
import com.slsmart.shared.web.PageResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Size;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.net.URI;
import java.util.List;
import java.util.UUID;
import org.springdoc.core.annotations.ParameterObject;
import org.springframework.data.domain.Pageable;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

@RestController
@RequestMapping("/api/v1/catalog")
@Tag(name = "Catálogo — produtos", description = "Produtos, variações, códigos de barras, combos, fichas técnicas e imagens")
public class ProductController {

    private final ProductService productService;

    public ProductController(ProductService productService) {
        this.productService = productService;
    }

    @GetMapping("/products")
    @PreAuthorize("hasAuthority('CATALOG_VIEW')")
    @Operation(summary = "Listar produtos", description = "Ordenação: name, createdAt, updatedAt. Padrão: name.")
    public PageResponse<ProductSummary> list(@Valid @ParameterObject ProductFilter filter,
                                             @ParameterObject Pageable pageable) {
        return productService.list(filter, pageable);
    }

    @GetMapping("/products/{id}")
    @PreAuthorize("hasAuthority('CATALOG_VIEW')")
    @Operation(summary = "Consultar produto")
    public ProductResponse get(@PathVariable UUID id) {
        return productService.get(id);
    }

    @PostMapping("/products")
    @PreAuthorize("hasAuthority('CATALOG_MANAGE')")
    @Operation(summary = "Cadastrar produto")
    public ResponseEntity<ProductResponse> create(@Valid @RequestBody ProductRequest request) {
        ProductResponse created = productService.create(request);
        return ResponseEntity.created(URI.create("/api/v1/catalog/products/" + created.id())).body(created);
    }

    @PutMapping("/products/{id}")
    @PreAuthorize("hasAuthority('CATALOG_MANAGE')")
    @Operation(summary = "Atualizar produto", description = "As variações informadas substituem as atuais.")
    public ProductResponse update(@PathVariable UUID id, @Valid @RequestBody ProductRequest request) {
        return productService.update(id, request);
    }

    @PostMapping("/products/{id}/activate")
    @PreAuthorize("hasAuthority('CATALOG_MANAGE')")
    @Operation(summary = "Ativar produto")
    public ProductResponse activate(@PathVariable UUID id) {
        return productService.activate(id);
    }

    @PostMapping("/products/{id}/deactivate")
    @PreAuthorize("hasAuthority('CATALOG_MANAGE')")
    @Operation(summary = "Desativar produto", description = "Bloqueado se o produto compõe combos ou receitas.")
    public ProductResponse deactivate(@PathVariable UUID id,
                                      @Valid @RequestBody(required = false) StatusChangeRequest request) {
        return productService.deactivate(id, request == null ? null : request.reason());
    }

    @DeleteMapping("/products/{id}")
    @PreAuthorize("hasAuthority('CATALOG_MANAGE')")
    @Operation(summary = "Excluir produto", description = "Somente se o produto não entrou em vendas, comandas, "
            + "delivery, estoque, combos, receitas ou promoções. Caso contrário, desative-o.")
    public ResponseEntity<Void> delete(@PathVariable UUID id) {
        productService.delete(id);
        return ResponseEntity.noContent().build();
    }

    @PostMapping(value = "/products/{id}/images", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @PreAuthorize("hasAuthority('CATALOG_MANAGE')")
    @Operation(summary = "Enviar imagem do produto", description = "JPEG, PNG ou WebP de até 5 MB; até 8 imagens por "
            + "produto. A imagem é convertida e redimensionada (1600 px e miniatura de 400 px).")
    public List<ImageResponse> addImage(@PathVariable UUID id, @RequestPart("file") MultipartFile file) {
        return productService.addImage(id, bytes(file));
    }

    @DeleteMapping("/products/{id}/images/{imageId}")
    @PreAuthorize("hasAuthority('CATALOG_MANAGE')")
    @Operation(summary = "Remover imagem do produto")
    public List<ImageResponse> removeImage(@PathVariable UUID id, @PathVariable UUID imageId) {
        return productService.removeImage(id, imageId);
    }

    @PutMapping("/products/{id}/images/order")
    @PreAuthorize("hasAuthority('CATALOG_MANAGE')")
    @Operation(summary = "Reordenar imagens", description = "A primeira imagem é a principal.")
    public List<ImageResponse> reorderImages(@PathVariable UUID id, @Valid @RequestBody ImageOrderRequest request) {
        return productService.reorderImages(id, request);
    }

    @GetMapping("/variants")
    @PreAuthorize("hasAuthority('CATALOG_VIEW')")
    @Operation(summary = "Buscar variações", description = "Seletor de itens para combos, fichas técnicas e promoções. "
            + "Aceita nome, código interno ou código de barras.")
    public PageResponse<VariantOption> variants(@RequestParam(required = false) @Size(max = 120) String search,
                                                @RequestParam(required = false) ProductType type,
                                                @RequestParam(required = false) Boolean sellable,
                                                @RequestParam(required = false) Boolean trackStock,
                                                @RequestParam(defaultValue = "true") boolean activeOnly,
                                                @RequestParam(required = false) UUID excludeProductId,
                                                @ParameterObject Pageable pageable) {
        return productService.searchVariants(search, type, sellable, trackStock, activeOnly, excludeProductId, pageable);
    }

    private static byte[] bytes(MultipartFile file) {
        try {
            return file.getBytes();
        } catch (IOException ex) {
            throw new UncheckedIOException("Falha ao ler o arquivo enviado", ex);
        }
    }
}
