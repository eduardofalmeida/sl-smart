package com.slsmart.tenant.controller;

import com.slsmart.shared.dto.StatusChangeRequest;
import com.slsmart.tenant.dto.StoreRequest;
import com.slsmart.tenant.dto.StoreResponse;
import com.slsmart.tenant.service.StoreService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.net.URI;
import java.util.List;
import java.util.UUID;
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
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

@RestController
@RequestMapping("/api/v1/stores")
@Tag(name = "Lojas", description = "Cadastro das lojas (filiais) da empresa")
@PreAuthorize("hasAuthority('STORES_MANAGE')")
public class StoreController {

    private final StoreService storeService;

    public StoreController(StoreService storeService) {
        this.storeService = storeService;
    }

    @GetMapping
    @Operation(summary = "Listar lojas da empresa")
    public List<StoreResponse> list() {
        return storeService.list();
    }

    @GetMapping("/{id}")
    @Operation(summary = "Consultar loja")
    public StoreResponse get(@PathVariable UUID id) {
        return storeService.get(id);
    }

    @PostMapping
    @Operation(summary = "Cadastrar loja", description = "O slug é gerado a partir do nome quando não informado.")
    public ResponseEntity<StoreResponse> create(@Valid @RequestBody StoreRequest request) {
        StoreResponse created = storeService.create(request);
        return ResponseEntity.created(URI.create("/api/v1/stores/" + created.id())).body(created);
    }

    @PutMapping("/{id}")
    @Operation(summary = "Atualizar loja", description = "Exige a versão atual do registro.")
    public StoreResponse update(@PathVariable UUID id, @Valid @RequestBody StoreRequest request) {
        return storeService.update(id, request);
    }

    @PostMapping("/{id}/activate")
    @Operation(summary = "Ativar loja")
    public StoreResponse activate(@PathVariable UUID id) {
        return storeService.activate(id);
    }

    @PostMapping("/{id}/deactivate")
    @Operation(summary = "Desativar loja", description = "A empresa deve manter ao menos uma loja ativa.")
    public StoreResponse deactivate(@PathVariable UUID id,
                                    @Valid @RequestBody(required = false) StatusChangeRequest request) {
        return storeService.deactivate(id, request == null ? null : request.reason());
    }

    @PostMapping(value = "/{id}/logo", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @Operation(summary = "Enviar logo da loja", description = "JPEG, PNG ou WebP de até 5 MB. A imagem é convertida e "
            + "redimensionada (1600 px e miniatura de 400 px).")
    public StoreResponse uploadLogo(@PathVariable UUID id, @RequestPart("file") MultipartFile file) {
        try {
            return storeService.updateLogo(id, file.getBytes());
        } catch (IOException ex) {
            throw new UncheckedIOException("Falha ao ler o arquivo enviado", ex);
        }
    }

    @DeleteMapping("/{id}/logo")
    @Operation(summary = "Remover logo da loja")
    public StoreResponse removeLogo(@PathVariable UUID id) {
        return storeService.removeLogo(id);
    }
}
