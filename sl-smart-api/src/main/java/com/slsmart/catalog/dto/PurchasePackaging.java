package com.slsmart.catalog.dto;

import com.slsmart.catalog.domain.MeasureUnit;
import java.math.BigDecimal;

/** Embalagem de compra de uma variação (D-126): 1 {@code unit} = {@code factor} unidades de estoque. */
public record PurchasePackaging(MeasureUnit unit, BigDecimal factor, MeasureUnit stockUnit) {

    /**
     * Unidade comercial da NF-e (uCom) reconhecida como esta embalagem: CX/CXA/CAIXA, PCT/PC/FD/FARDO, DZ.
     * Unidades diferentes ou não reconhecidas são tratadas como unidade de estoque.
     */
    public boolean matchesInvoiceUnit(String invoiceUnit) {
        if (invoiceUnit == null) {
            return false;
        }
        String normalized = invoiceUnit.trim().toUpperCase(java.util.Locale.ROOT).replaceAll("[^A-Z]", "");
        MeasureUnit parsed = switch (normalized) {
            case "CX", "CXA", "CAIXA" -> MeasureUnit.CX;
            case "PCT", "PC", "PACOTE", "FD", "FARDO" -> MeasureUnit.PCT;
            case "DZ", "DUZIA" -> MeasureUnit.DZ;
            default -> null;
        };
        return parsed != null && parsed == unit && unit != stockUnit;
    }
}
