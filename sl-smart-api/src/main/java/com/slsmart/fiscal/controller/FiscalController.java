package com.slsmart.fiscal.controller;

import com.slsmart.fiscal.dto.FiscalCancelRequest;
import com.slsmart.fiscal.dto.FiscalDocumentResponse;
import com.slsmart.fiscal.dto.FiscalIssueRequest;
import com.slsmart.fiscal.dto.FiscalProviderStatus;
import com.slsmart.fiscal.dto.FiscalUnusedRequest;
import com.slsmart.fiscal.service.FiscalService;
import com.slsmart.shared.web.PageResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.net.URI;
import java.util.UUID;
import org.springdoc.core.annotations.ParameterObject;
import org.springframework.data.domain.Pageable;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/fiscal")
@Tag(name = "Fiscal", description = "Emissão, cancelamento e inutilização. Mock nunca é válido (RN-FIS-01).")
public class FiscalController {

    private final FiscalService fiscal;

    public FiscalController(FiscalService fiscal) {
        this.fiscal = fiscal;
    }

    @GetMapping("/provider")
    @PreAuthorize("hasAnyAuthority('FINANCE_VIEW','FINANCE_MANAGE')")
    @Operation(summary = "Provedor fiscal ativo e status de homologação")
    public FiscalProviderStatus provider() {
        return fiscal.providerStatus();
    }

    @GetMapping("/documents")
    @PreAuthorize("hasAnyAuthority('FINANCE_VIEW','FINANCE_MANAGE')")
    public PageResponse<FiscalDocumentResponse> list(@ParameterObject Pageable pageable) {
        return fiscal.list(pageable);
    }

    @GetMapping("/documents/{id}")
    @PreAuthorize("hasAnyAuthority('FINANCE_VIEW','FINANCE_MANAGE')")
    public FiscalDocumentResponse get(@PathVariable UUID id) {
        return fiscal.get(id);
    }

    @GetMapping("/documents/{id}/pdf")
    @PreAuthorize("hasAnyAuthority('FINANCE_VIEW','FINANCE_MANAGE')")
    @Operation(summary = "Baixar PDF do documento")
    public ResponseEntity<byte[]> pdf(@PathVariable UUID id) {
        byte[] pdf = fiscal.pdf(id);
        return ResponseEntity.ok()
                .contentType(MediaType.APPLICATION_OCTET_STREAM)
                .header(HttpHeaders.CONTENT_DISPOSITION, ContentDisposition.attachment()
                        .filename("fiscal-" + id + ".pdf").build().toString())
                .body(pdf);
    }

    @PostMapping("/documents")
    @PreAuthorize("hasAuthority('FINANCE_MANAGE')")
    @Operation(summary = "Emitir documento da venda")
    public ResponseEntity<FiscalDocumentResponse> issue(@Valid @RequestBody FiscalIssueRequest request) {
        FiscalDocumentResponse created = fiscal.issue(request);
        return ResponseEntity.created(URI.create("/api/v1/fiscal/documents/" + created.id())).body(created);
    }

    @PostMapping("/documents/{id}/cancel")
    @PreAuthorize("hasAuthority('FINANCE_MANAGE')")
    public FiscalDocumentResponse cancel(@PathVariable UUID id, @Valid @RequestBody FiscalCancelRequest request) {
        return fiscal.cancel(id, request);
    }

    @PostMapping("/documents/unused")
    @PreAuthorize("hasAuthority('FINANCE_MANAGE')")
    @Operation(summary = "Inutilizar número")
    public ResponseEntity<FiscalDocumentResponse> unused(@Valid @RequestBody FiscalUnusedRequest request) {
        FiscalDocumentResponse created = fiscal.unused(request);
        return ResponseEntity.created(URI.create("/api/v1/fiscal/documents/" + created.id())).body(created);
    }
}
