package com.slsmart.fiscal.service;

import com.slsmart.fiscal.domain.FiscalDocument;
import com.slsmart.fiscal.domain.FiscalStatus;
import com.slsmart.fiscal.config.FiscalProperties;
import com.slsmart.fiscal.dto.FiscalCancelRequest;
import com.slsmart.fiscal.dto.FiscalDocumentResponse;
import com.slsmart.fiscal.dto.FiscalIssueRequest;
import com.slsmart.fiscal.dto.FiscalProviderStatus;
import com.slsmart.fiscal.dto.FiscalUnusedRequest;
import com.slsmart.fiscal.provider.FiscalIssueCommand;
import com.slsmart.fiscal.provider.FiscalIssueResult;
import com.slsmart.fiscal.provider.FiscalProvider;
import com.slsmart.fiscal.repository.FiscalDocumentRepository;
import com.slsmart.sales.domain.Sale;
import com.slsmart.sales.repository.SaleRepository;
import com.slsmart.shared.audit.AuditActions;
import com.slsmart.shared.audit.AuditEvent;
import com.slsmart.shared.exception.BusinessRuleException;
import com.slsmart.shared.exception.ResourceNotFoundException;
import com.slsmart.shared.tenant.StoreContext;
import com.slsmart.shared.tenant.TenantContext;
import com.slsmart.shared.web.PageResponse;
import com.slsmart.shared.web.Pageables;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import java.util.UUID;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class FiscalService {

    static final String ENTITY = "FISCAL_DOCUMENT";
    private static final int DEFAULT_SERIES = 1;
    private static final Map<String, String> SORTS = Map.of("createdAt", "createdAt", "number", "number");

    private final FiscalDocumentRepository documents;
    private final SaleRepository sales;
    private final FiscalProvider provider;
    private final FiscalProperties properties;
    private final ApplicationEventPublisher events;

    public FiscalService(FiscalDocumentRepository documents, SaleRepository sales, FiscalProvider provider,
                         FiscalProperties properties, ApplicationEventPublisher events) {
        this.documents = documents;
        this.sales = sales;
        this.provider = provider;
        this.properties = properties;
        this.events = events;
    }

    @Transactional(readOnly = true)
    public PageResponse<FiscalDocumentResponse> list(Pageable pageable) {
        return PageResponse.of(documents.findByStoreId(StoreContext.requireStoreId(),
                Pageables.sanitize(pageable, SORTS, Sort.by(Sort.Direction.DESC, "createdAt"))),
                doc -> toResponse(doc, false));
    }

    @Transactional(readOnly = true)
    public FiscalDocumentResponse get(UUID id) {
        return toResponse(load(id), true);
    }

    @Transactional(readOnly = true)
    public byte[] pdf(UUID id) {
        FiscalDocument document = load(id);
        if (document.getPdf() == null || document.getPdf().length == 0) {
            throw new BusinessRuleException("Este documento não possui PDF.");
        }
        return document.getPdf();
    }

    @Transactional
    public FiscalDocumentResponse issue(FiscalIssueRequest request) {
        Sale sale = sales.findByIdAndStoreId(request.saleId(), StoreContext.requireStoreId())
                .orElseThrow(() -> new ResourceNotFoundException("Venda"));
        if (!sale.completed()) {
            throw new BusinessRuleException("Só é possível emitir documento fiscal de uma venda concluída.");
        }
        if (documents.existsBySaleIdAndKindAndStatus(sale.getId(), request.kind(), FiscalStatus.ISSUED)) {
            throw new BusinessRuleException("Já existe um documento emitido desta espécie para a venda.");
        }
        int series = DEFAULT_SERIES;
        int number = documents.maxNumber(sale.getStoreId(), request.kind(), series) + 1;
        FiscalIssueResult result = provider.issue(new FiscalIssueCommand(sale, request.kind(), number, series));
        FiscalDocument saved = documents.saveAndFlush(new FiscalDocument(TenantContext.requireTenantId(),
                sale.getStoreId(), sale.getId(), request.kind(), FiscalStatus.ISSUED, number, series,
                result.accessKey(), result.protocol(), result.xml(), result.pdf(), result.mock()));
        FiscalDocumentResponse response = toResponse(saved, true);
        events.publishEvent(AuditEvent.of(AuditActions.FISCAL_ISSUED).entity(ENTITY, saved.getId())
                .change(null, response).build());
        return response;
    }

    @Transactional
    public FiscalDocumentResponse cancel(UUID id, FiscalCancelRequest request) {
        FiscalDocument document = load(id);
        provider.cancel(document.getAccessKey(), request.reason().trim());
        document.cancel(request.reason().trim());
        FiscalDocument saved = documents.saveAndFlush(document);
        FiscalDocumentResponse response = toResponse(saved, true);
        events.publishEvent(AuditEvent.of(AuditActions.FISCAL_CANCELLED).entity(ENTITY, saved.getId())
                .change(null, response).build());
        return response;
    }

    @Transactional
    public FiscalDocumentResponse unused(FiscalUnusedRequest request) {
        UUID storeId = StoreContext.requireStoreId();
        if (documents.existsByStoreIdAndKindAndSeriesAndNumber(storeId, request.kind(), request.series(),
                request.number())) {
            throw new BusinessRuleException("Este número já foi utilizado ou inutilizado.");
        }
        FiscalDocument saved = documents.saveAndFlush(new FiscalDocument(TenantContext.requireTenantId(), storeId, null,
                request.kind(), FiscalStatus.UNUSED, request.number(), request.series(), null, null, null, null,
                provider.mock()));
        FiscalDocumentResponse response = toResponse(saved, false);
        events.publishEvent(AuditEvent.of(AuditActions.FISCAL_UNUSED).entity(ENTITY, saved.getId())
                .change(null, response).build());
        return response;
    }

    public String providerName() {
        return provider.name();
    }

    public FiscalProviderStatus providerStatus() {
        boolean certificateConfigured = properties.certificatePath() != null
                && !properties.certificatePath().isBlank()
                && Files.isRegularFile(Path.of(properties.certificatePath()));
        String message;
        if (provider.mock()) {
            message = "Provedor mock ativo — documentos sem validade fiscal.";
        } else if (!provider.homologated()) {
            message = "Provedor preparado; emissão real aguarda homologação SEFAZ.";
        } else if (!certificateConfigured) {
            message = "Homologado, mas certificado não encontrado no caminho configurado.";
        } else {
            message = "Provedor pronto para emissão.";
        }
        return new FiscalProviderStatus(provider.name(), provider.mock(), provider.homologated(),
                certificateConfigured, message);
    }

    FiscalDocument load(UUID id) {
        return documents.findByIdAndStoreId(id, StoreContext.requireStoreId())
                .orElseThrow(() -> new ResourceNotFoundException("Documento fiscal"));
    }

    static FiscalDocumentResponse toResponse(FiscalDocument document, boolean includeXml) {
        return new FiscalDocumentResponse(document.getId(), document.getSaleId(), document.getKind(),
                document.getStatus(), document.getNumber(), document.getSeries(), document.getAccessKey(),
                document.getProtocol(), includeXml ? document.getXml() : null, document.isMock(), document.valid(),
                document.getCancelReason(), document.getCreatedAt(), document.getUpdatedAt(), document.getVersion());
    }
}
