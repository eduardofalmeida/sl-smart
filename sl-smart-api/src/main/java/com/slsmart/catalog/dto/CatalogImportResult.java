package com.slsmart.catalog.dto;

/** Resultado da importação após validar todas as linhas e gravar em uma única transação. */
public record CatalogImportResult(int createdProducts, int updatedProducts, int variantRows) {
}
