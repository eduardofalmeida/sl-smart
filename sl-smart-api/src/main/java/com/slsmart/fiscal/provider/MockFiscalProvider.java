package com.slsmart.fiscal.provider;

import com.slsmart.fiscal.domain.FiscalKind;
import com.slsmart.sales.domain.Sale;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Instant;
import java.util.Locale;

/**
 * Somente desenvolvimento e testes. O XML/PDF deixam explícito que não há validade fiscal.
 */
public class MockFiscalProvider implements FiscalProvider {

    private final Clock clock;

    public MockFiscalProvider(Clock clock) {
        this.clock = clock;
    }

    @Override
    public String name() {
        return "mock";
    }

    @Override
    public boolean mock() {
        return true;
    }

    @Override
    public FiscalIssueResult issue(FiscalIssueCommand command) {
        Sale sale = command.sale();
        Instant now = clock.instant();
        String accessKey = accessKey(command.kind(), command.number(), command.series(), sale.getNumber());
        String protocol = Long.toString(now.toEpochMilli());
        String xml = """
                <?xml version="1.0" encoding="UTF-8"?>
                <slSmartMockFiscal valid="false">
                  <warning>DOCUMENTO MOCK — NÃO É EMISSÃO FISCAL VÁLIDA</warning>
                  <kind>%s</kind>
                  <number>%d</number>
                  <series>%d</series>
                  <saleNumber>%s</saleNumber>
                  <total>%s</total>
                  <accessKey>%s</accessKey>
                  <issuedAt>%s</issuedAt>
                </slSmartMockFiscal>
                """.formatted(command.kind(), command.number(), command.series(), sale.getNumber(),
                sale.getTotal().toPlainString(), accessKey, now);
        byte[] pdf = ("%%MOCK-PDF-NOT-VALID\n" + xml).getBytes(StandardCharsets.UTF_8);
        return new FiscalIssueResult(accessKey, protocol, xml, pdf, true);
    }

    @Override
    public void cancel(String accessKey, String reason) {
        // O mock só registra o cancelamento localmente; não há SEFAZ.
    }

    private static String accessKey(FiscalKind kind, int number, int series, String saleNumber) {
        String model = switch (kind) {
            case NFCE -> "65";
            case SAT -> "59";
            case NFE -> "55";
        };
        String digits = (model + String.format(Locale.ROOT, "%03d%09d", series, number) + saleNumber.replaceAll("\\D", "")
                + "000000000000000000000000").replaceAll("[^0-9]", "");
        return (digits + "0".repeat(44)).substring(0, 44);
    }
}
