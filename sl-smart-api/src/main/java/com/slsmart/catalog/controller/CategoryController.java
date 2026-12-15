package com.slsmart.catalog.controller;

import com.slsmart.catalog.dto.CategoryRequest;
import com.slsmart.catalog.dto.CategoryResponse;
import com.slsmart.catalog.service.CategoryService;
import com.slsmart.shared.dto.StatusChangeRequest;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.net.URI;
import java.util.List;
import java.util.UUID;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/catalog/categories")
@Tag(name = "Catálogo — categorias", description = "Categorias e subcategorias (dois níveis) do catálogo da empresa")
public class CategoryController {

    private final CategoryService categoryService;

    public CategoryController(CategoryService categoryService) {
        this.categoryService = categoryService;
    }

    @GetMapping
    @PreAuthorize("hasAuthority('CATALOG_VIEW')")
    @Operation(summary = "Listar categorias", description = "Todas as categorias, ordenadas por posição e nome.")
    public List<CategoryResponse> list() {
        return categoryService.list();
    }

    @GetMapping("/{id}")
    @PreAuthorize("hasAuthority('CATALOG_VIEW')")
    @Operation(summary = "Consultar categoria")
    public CategoryResponse get(@PathVariable UUID id) {
        return categoryService.get(id);
    }

    @PostMapping
    @PreAuthorize("hasAuthority('CATALOG_MANAGE')")
    @Operation(summary = "Cadastrar categoria", description = "Informe parentId para criar uma subcategoria.")
    public ResponseEntity<CategoryResponse> create(@Valid @RequestBody CategoryRequest request) {
        CategoryResponse created = categoryService.create(request);
        return ResponseEntity.created(URI.create("/api/v1/catalog/categories/" + created.id())).body(created);
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasAuthority('CATALOG_MANAGE')")
    @Operation(summary = "Atualizar categoria")
    public CategoryResponse update(@PathVariable UUID id, @Valid @RequestBody CategoryRequest request) {
        return categoryService.update(id, request);
    }

    @PostMapping("/{id}/activate")
    @PreAuthorize("hasAuthority('CATALOG_MANAGE')")
    @Operation(summary = "Ativar categoria")
    public CategoryResponse activate(@PathVariable UUID id) {
        return categoryService.activate(id);
    }

    @PostMapping("/{id}/deactivate")
    @PreAuthorize("hasAuthority('CATALOG_MANAGE')")
    @Operation(summary = "Desativar categoria", description = "Os produtos da categoria e de suas subcategorias deixam de ser oferecidos na venda.")
    public CategoryResponse deactivate(@PathVariable UUID id,
                                       @Valid @RequestBody(required = false) StatusChangeRequest request) {
        return categoryService.deactivate(id, request == null ? null : request.reason());
    }

    @DeleteMapping("/{id}")
    @PreAuthorize("hasAuthority('CATALOG_MANAGE')")
    @Operation(summary = "Excluir categoria", description = "Somente categorias sem subcategorias, produtos ou promoções.")
    public ResponseEntity<Void> delete(@PathVariable UUID id) {
        categoryService.delete(id);
        return ResponseEntity.noContent().build();
    }
}
