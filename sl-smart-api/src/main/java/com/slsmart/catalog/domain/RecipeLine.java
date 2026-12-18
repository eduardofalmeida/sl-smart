package com.slsmart.catalog.domain;

import java.math.BigDecimal;

/**
 * Linha planejada da ficha técnica: {@code quantity} na unidade do insumo e, quando o usuário digitou em
 * outra unidade, a quantidade e a unidade digitadas (D-126).
 */
public record RecipeLine(BigDecimal quantity, MeasureUnit inputUnit, BigDecimal inputQuantity) {

    public static RecipeLine of(BigDecimal quantity) {
        return new RecipeLine(quantity, null, null);
    }
}
