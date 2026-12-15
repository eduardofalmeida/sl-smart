package com.slsmart.inventory.service;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.Test;

class PurchaseXmlImportServiceTest {

    @Test
    void parsesMinimalNfeXml() {
        String xml = """
                <?xml version="1.0" encoding="UTF-8"?>
                <nfeProc>
                  <protNFe><infProt><chNFe>35240112345678000190550010000000011000000010</chNFe></infProt></protNFe>
                  <NFe>
                    <infNFe Id="NFe35240112345678000190550010000000011000000010">
                      <emit>
                        <CNPJ>12345678000190</CNPJ>
                        <xNome>Fornecedor Teste LTDA</xNome>
                      </emit>
                      <det nItem="1">
                        <prod>
                          <cProd>SKU-1</cProd>
                          <cEAN>7891000100103</cEAN>
                          <xProd>Produto Exemplo</xProd>
                          <qCom>2.0000</qCom>
                          <vUnCom>10.50</vUnCom>
                        </prod>
                      </det>
                    </infNFe>
                  </NFe>
                </nfeProc>
                """;
        var parsed = PurchaseXmlImportService.parse(xml.getBytes(StandardCharsets.UTF_8));
        assertThat(parsed.accessKey()).isEqualTo("35240112345678000190550010000000011000000010");
        assertThat(parsed.supplierDocument()).isEqualTo("12345678000190");
        assertThat(parsed.supplierName()).isEqualTo("Fornecedor Teste LTDA");
        assertThat(parsed.items()).hasSize(1);
        assertThat(parsed.items().getFirst().ean()).isEqualTo("7891000100103");
        assertThat(parsed.items().getFirst().quantity()).isEqualByComparingTo(new BigDecimal("2.00"));
        assertThat(parsed.items().getFirst().unitCost()).isEqualByComparingTo(new BigDecimal("10.50"));
    }
}
