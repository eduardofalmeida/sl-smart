package com.slsmart.catalog.domain;

import java.math.BigDecimal;
import java.util.UUID;

/** Dados cadastrais do produto (já validados e normalizados). */
public record ProductDetails(
        UUID categoryId,
        String name,
        String description,
        MeasureUnit unit,
        boolean sellable,
        boolean trackStock,
        BigDecimal minStock,
        boolean ageRestricted,
        boolean sendToKitchen,
        String ncm,
        String cest,
        String cfop,
        String kitchenStationCode,
        boolean serviceFeeExempt) {

    public ProductDetails(UUID categoryId, String name, String description, MeasureUnit unit, boolean sellable,
                          boolean trackStock, BigDecimal minStock, boolean ageRestricted, boolean sendToKitchen,
                          String ncm, String cest, String cfop) {
        this(categoryId, name, description, unit, sellable, trackStock, minStock, ageRestricted, sendToKitchen, ncm,
                cest, cfop, null, false);
    }
}
