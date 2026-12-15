package com.slsmart.catalog.controller;

import com.slsmart.catalog.dto.CatalogImportResult;
import com.slsmart.catalog.service.CatalogExportService;
import com.slsmart.catalog.service.CatalogImportService;
import com.slsmart.catalog.service.CatalogWorkbook;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.io.IOException;
import java.io.UncheckedIOException;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

@RestController
@RequestMapping("/api/v1/catalog")
@Tag(name = "Catálogo — importação e exportação", description = "Planilha de produtos, variações, códigos e categorias")
public class CatalogFileController {

    private final CatalogImportService importService;
    private final CatalogExportService exportService;

    public CatalogFileController(CatalogImportService importService, CatalogExportService exportService) {
        this.importService = importService;
        this.exportService = exportService;
    }

    @GetMapping("/export")
    @PreAuthorize("hasAuthority('CATALOG_VIEW')")
    @Operation(summary = "Exportar catálogo", description = "Produtos comuns (sem combos). Formato: csv ou xlsx.")
    public ResponseEntity<byte[]> export(@RequestParam(defaultValue = "xlsx") String format) {
        return file(exportService.export(format));
    }

    @GetMapping("/import/template")
    @PreAuthorize("hasAuthority('CATALOG_MANAGE')")
    @Operation(summary = "Baixar modelo de importação")
    public ResponseEntity<byte[]> template(@RequestParam(defaultValue = "xlsx") String format) {
        return file(exportService.template(format));
    }

    @PostMapping(value = "/import", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @PreAuthorize("hasAuthority('CATALOG_MANAGE')")
    @Operation(summary = "Importar catálogo", description = "CSV ou XLSX. Todas as linhas são validadas antes de gravar; "
            + "se houver erro, nada é persistido. Combos, adicionais, receitas e imagens não entram na planilha.")
    public CatalogImportResult importFile(@RequestPart("file") MultipartFile file) {
        try {
            return importService.importFile(file.getOriginalFilename(), file.getBytes());
        } catch (IOException ex) {
            throw new UncheckedIOException("Falha ao ler o arquivo enviado", ex);
        }
    }

    private static ResponseEntity<byte[]> file(CatalogWorkbook.FileContent content) {
        return ResponseEntity.ok()
                .contentType(MediaType.parseMediaType(content.contentType().split(";")[0].trim()))
                .header(HttpHeaders.CONTENT_DISPOSITION, ContentDisposition.attachment()
                        .filename(content.fileName())
                        .build()
                        .toString())
                .body(content.bytes());
    }
}
