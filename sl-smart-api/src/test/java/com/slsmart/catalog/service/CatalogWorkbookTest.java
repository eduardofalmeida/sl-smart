package com.slsmart.catalog.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.slsmart.catalog.service.CatalogWorkbook.Line;
import com.slsmart.shared.exception.ApiException;
import com.slsmart.shared.exception.ErrorCode;
import com.slsmart.shared.validation.Gtin;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

class CatalogWorkbookTest {

    @Test
    void csvRoundTripPreservesColumnsAndAcceptsBrazilianNumbers() {
        String body = """
                categoria,subcategoria,nome,descricao,unidade,vendavel,controla_estoque,estoque_minimo,maioridade,envia_cozinha,ncm,cest,cfop,tags,variacao,codigo,preco,custo,codigos_barras,ativo
                Bebidas,Cervejas,Pilsen,Long neck,UN,sim,sim,"6,0",sim,nao,22030000,,,gelada,Lata,CERV-LATA,"9,90","5,40",,sim
                """;
        List<Line> lines = CatalogWorkbook.parse("produtos.csv", body.getBytes(StandardCharsets.UTF_8));
        assertThat(lines).hasSize(1);
        assertThat(lines.get(0).get(CatalogColumn.NOME)).isEqualTo("Pilsen");
        assertThat(CatalogValues.decimal(lines.get(0).get(CatalogColumn.PRECO))).contains(new BigDecimal("9.90"));
        assertThat(CatalogValues.bool(lines.get(0).get(CatalogColumn.MAIORIDADE))).contains(true);

        CatalogWorkbook.FileContent written = CatalogWorkbook.write(CatalogWorkbook.exampleRows(), "csv");
        assertThat(written.fileName()).endsWith(".csv");
        List<Line> reparsed = CatalogWorkbook.parse(written.fileName(), written.bytes());
        assertThat(reparsed.get(0).get(CatalogColumn.NOME)).isEqualTo("Cerveja Pilsen 600ml");
        assertThat(Gtin.isValid(Gtin.normalize(reparsed.get(0).get(CatalogColumn.CODIGOS_BARRAS)))).isTrue();

        CatalogWorkbook.FileContent xlsx = CatalogWorkbook.write(CatalogWorkbook.exampleRows(), "xlsx");
        assertThat(CatalogWorkbook.parse(xlsx.fileName(), xlsx.bytes())).hasSize(1);
    }

    @Test
    void rejectsEmptyFileUnknownExtensionAndMissingRequiredHeaders() {
        assertThatThrownBy(() -> CatalogWorkbook.parse("a.csv", new byte[0]))
                .isInstanceOf(ApiException.class)
                .extracting(ex -> ((ApiException) ex).getErrorCode())
                .isEqualTo(ErrorCode.VALIDATION_ERROR);
        assertThatThrownBy(() -> CatalogWorkbook.parse("foto.png", "x".getBytes(StandardCharsets.UTF_8)))
                .isInstanceOf(ApiException.class)
                .extracting(ex -> ((ApiException) ex).getErrorCode())
                .isEqualTo(ErrorCode.UNSUPPORTED_MEDIA_TYPE);
        String bad = "foo,bar\n1,2\n";
        assertThatThrownBy(() -> CatalogWorkbook.parse("a.csv", bad.getBytes(StandardCharsets.UTF_8)))
                .isInstanceOf(ApiException.class);
    }

    @Test
    void guardsSpreadsheetFormulasOnExport() {
        Map<CatalogColumn, String> row = new java.util.EnumMap<>(CatalogWorkbook.exampleRows().get(0));
        row.put(CatalogColumn.NOME, "=CMD()");
        byte[] csv = CatalogWorkbook.write(List.of(row), "csv").bytes();
        assertThat(new String(csv, StandardCharsets.UTF_8)).contains("'=CMD()");
    }
}
