package com.slsmart.fiscal.provider;

import static org.assertj.core.api.Assertions.assertThat;

import com.slsmart.fiscal.domain.FiscalKind;
import com.slsmart.sales.domain.Sale;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

class MockFiscalProviderTest {

    @Test
    void issueMarksDocumentInvalid() {
        Sale sale = new Sale(UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID(), "S-1", UUID.randomUUID(), null,
                null);
        ReflectionTestUtils.setField(sale, "total", new BigDecimal("8.90"));
        MockFiscalProvider provider = new MockFiscalProvider(
                Clock.fixed(Instant.parse("2026-10-30T18:00:00Z"), ZoneOffset.UTC));
        FiscalIssueResult result = provider.issue(new FiscalIssueCommand(sale, FiscalKind.NFCE, 1, 1));
        assertThat(provider.mock()).isTrue();
        assertThat(result.mock()).isTrue();
        assertThat(result.accessKey()).hasSize(44);
        assertThat(result.xml()).contains("NÃO É EMISSÃO FISCAL VÁLIDA");
        assertThat(new String(result.pdf())).contains("MOCK-PDF-NOT-VALID");
    }
}
