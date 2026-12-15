package com.slsmart.fiscal.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.slsmart.fiscal.domain.FiscalDocument;
import com.slsmart.fiscal.domain.FiscalKind;
import com.slsmart.fiscal.domain.FiscalStatus;
import com.slsmart.fiscal.dto.FiscalCancelRequest;
import com.slsmart.fiscal.dto.FiscalIssueRequest;
import com.slsmart.fiscal.dto.FiscalUnusedRequest;
import com.slsmart.fiscal.provider.FiscalIssueResult;
import com.slsmart.fiscal.config.FiscalProperties;
import com.slsmart.fiscal.provider.FiscalProvider;
import com.slsmart.fiscal.provider.NoneFiscalProvider;
import com.slsmart.fiscal.provider.PreparedFiscalProvider;
import com.slsmart.fiscal.repository.FiscalDocumentRepository;
import com.slsmart.sales.domain.Sale;
import com.slsmart.sales.domain.SaleStatus;
import com.slsmart.sales.repository.SaleRepository;
import com.slsmart.shared.exception.BusinessRuleException;
import com.slsmart.shared.tenant.StoreContext;
import com.slsmart.shared.tenant.TenantContext;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.test.util.ReflectionTestUtils;

@ExtendWith(MockitoExtension.class)
class FiscalServiceTest {

    @Mock
    private FiscalDocumentRepository documents;
    @Mock
    private SaleRepository sales;
    @Mock
    private FiscalProvider provider;
    @Mock
    private ApplicationEventPublisher events;

    private FiscalService service;
    private final UUID tenantId = UUID.randomUUID();
    private final UUID storeId = UUID.randomUUID();
    private final UUID saleId = UUID.randomUUID();

    @BeforeEach
    void setUp() {
        service = new FiscalService(documents, sales, provider, new FiscalProperties("mock", ""), events);
        TenantContext.enterTenant(tenantId);
        StoreContext.set(storeId);
    }

    @AfterEach
    void tearDown() {
        TenantContext.clear();
        StoreContext.clear();
    }

    @Test
    void issueRejectsIncompleteSale() {
        Sale sale = sale(SaleStatus.SUSPENDED);
        when(sales.findByIdAndStoreId(saleId, storeId)).thenReturn(Optional.of(sale));
        assertThatThrownBy(() -> service.issue(new FiscalIssueRequest(saleId, FiscalKind.NFCE)))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessageContaining("concluída");
    }

    @Test
    void issueStoresMockAsInvalid() {
        Sale sale = sale(SaleStatus.COMPLETED);
        when(sales.findByIdAndStoreId(saleId, storeId)).thenReturn(Optional.of(sale));
        when(documents.existsBySaleIdAndKindAndStatus(saleId, FiscalKind.NFCE, FiscalStatus.ISSUED)).thenReturn(false);
        when(documents.maxNumber(storeId, FiscalKind.NFCE, 1)).thenReturn(4);
        when(provider.issue(any())).thenReturn(new FiscalIssueResult("1".repeat(44), "p1", "<xml/>",
                "pdf".getBytes(StandardCharsets.UTF_8), true));
        when(documents.saveAndFlush(any(FiscalDocument.class))).thenAnswer(invocation -> {
            FiscalDocument document = invocation.getArgument(0);
            ReflectionTestUtils.setField(document, "id", UUID.randomUUID());
            return document;
        });

        var response = service.issue(new FiscalIssueRequest(saleId, FiscalKind.NFCE));
        assertThat(response.mock()).isTrue();
        assertThat(response.valid()).isFalse();
        assertThat(response.number()).isEqualTo(5);
        assertThat(response.status()).isEqualTo(FiscalStatus.ISSUED);
    }

    @Test
    void issueRejectsDuplicate() {
        when(sales.findByIdAndStoreId(saleId, storeId)).thenReturn(Optional.of(sale(SaleStatus.COMPLETED)));
        when(documents.existsBySaleIdAndKindAndStatus(saleId, FiscalKind.NFCE, FiscalStatus.ISSUED)).thenReturn(true);
        assertThatThrownBy(() -> service.issue(new FiscalIssueRequest(saleId, FiscalKind.NFCE)))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessageContaining("Já existe");
    }

    @Test
    void cancelIssuedDocument() {
        FiscalDocument document = issued();
        when(documents.findByIdAndStoreId(document.getId(), storeId)).thenReturn(Optional.of(document));
        when(documents.saveAndFlush(document)).thenReturn(document);
        var response = service.cancel(document.getId(), new FiscalCancelRequest("erro de digitação"));
        assertThat(response.status()).isEqualTo(FiscalStatus.CANCELLED);
        assertThat(response.cancelReason()).isEqualTo("erro de digitação");
        verify(provider).cancel(eq(document.getAccessKey()), eq("erro de digitação"));
    }

    @Test
    void unusedRejectsExistingNumber() {
        when(documents.existsByStoreIdAndKindAndSeriesAndNumber(storeId, FiscalKind.SAT, 1, 9)).thenReturn(true);
        assertThatThrownBy(() -> service.unused(new FiscalUnusedRequest(FiscalKind.SAT, 9, 1)))
                .isInstanceOf(BusinessRuleException.class);
    }

    @Test
    void unusedPersistsGap() {
        when(documents.existsByStoreIdAndKindAndSeriesAndNumber(storeId, FiscalKind.SAT, 1, 9)).thenReturn(false);
        when(provider.mock()).thenReturn(true);
        when(documents.saveAndFlush(any(FiscalDocument.class))).thenAnswer(invocation -> {
            FiscalDocument document = invocation.getArgument(0);
            ReflectionTestUtils.setField(document, "id", UUID.randomUUID());
            return document;
        });
        var response = service.unused(new FiscalUnusedRequest(FiscalKind.SAT, 9, 1));
        assertThat(response.status()).isEqualTo(FiscalStatus.UNUSED);
        assertThat(response.mock()).isTrue();
        assertThat(response.valid()).isFalse();
    }

    @Test
    void preparedAndNoneProvidersRefuse() {
        NoneFiscalProvider none = new NoneFiscalProvider();
        PreparedFiscalProvider nfce = new PreparedFiscalProvider("nfce");
        Sale sale = sale(SaleStatus.COMPLETED);
        assertThatThrownBy(() -> none.issue(new com.slsmart.fiscal.provider.FiscalIssueCommand(sale, FiscalKind.NFCE, 1, 1)))
                .isInstanceOf(BusinessRuleException.class);
        assertThatThrownBy(() -> nfce.issue(new com.slsmart.fiscal.provider.FiscalIssueCommand(sale, FiscalKind.NFCE, 1, 1)))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessageContaining("homologado");
    }

    private Sale sale(SaleStatus status) {
        Sale sale = new Sale(tenantId, storeId, UUID.randomUUID(), "S-100", UUID.randomUUID(), null, null);
        ReflectionTestUtils.setField(sale, "id", saleId);
        ReflectionTestUtils.setField(sale, "status", status);
        ReflectionTestUtils.setField(sale, "total", new BigDecimal("10.00"));
        return sale;
    }

    private FiscalDocument issued() {
        FiscalDocument document = new FiscalDocument(tenantId, storeId, saleId, FiscalKind.NFCE, FiscalStatus.ISSUED,
                1, 1, "1".repeat(44), "p1", "<xml/>", "pdf".getBytes(StandardCharsets.UTF_8), true);
        ReflectionTestUtils.setField(document, "id", UUID.randomUUID());
        return document;
    }
}
