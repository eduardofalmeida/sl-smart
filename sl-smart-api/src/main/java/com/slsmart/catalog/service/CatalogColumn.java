package com.slsmart.catalog.service;

import java.text.Normalizer;
import java.util.Arrays;
import java.util.Locale;
import java.util.Map;
import java.util.stream.Collectors;

/** Colunas da planilha de produtos (CSV/XLSX). Os cabeçalhos aceitam acento e caixa livres. */
public enum CatalogColumn {
    CATEGORIA("categoria"),
    SUBCATEGORIA("subcategoria"),
    NOME("nome"),
    DESCRICAO("descricao"),
    UNIDADE("unidade"),
    VENDAVEL("vendavel"),
    CONTROLA_ESTOQUE("controla_estoque"),
    ESTOQUE_MINIMO("estoque_minimo"),
    MAIORIDADE("maioridade"),
    ENVIA_COZINHA("envia_cozinha"),
    NCM("ncm"),
    CEST("cest"),
    CFOP("cfop"),
    TAGS("tags"),
    VARIACAO("variacao"),
    CODIGO("codigo"),
    PRECO("preco"),
    CUSTO("custo"),
    CODIGOS_BARRAS("codigos_barras"),
    ATIVO("ativo");

    private final String header;

    CatalogColumn(String header) {
        this.header = header;
    }

    public String header() {
        return header;
    }

    public static String[] headers() {
        return Arrays.stream(values()).map(CatalogColumn::header).toArray(String[]::new);
    }

    public static Map<String, CatalogColumn> index() {
        return Arrays.stream(values()).collect(Collectors.toMap(column -> normalize(column.header), column -> column));
    }

    public static String normalize(String value) {
        if (value == null) {
            return "";
        }
        String folded = Normalizer.normalize(value, Normalizer.Form.NFD).replaceAll("\\p{M}+", "");
        return folded.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]+", "_").replaceAll("^_|_$", "");
    }
}
