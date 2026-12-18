package com.slsmart.catalog.domain;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Optional;

/**
 * Conversão entre unidades de medida da ficha técnica (D-126): massa (g ↔ kg), volume (ml ↔ l) e
 * contagem (dz ↔ un). Caixa e pacote dependem do fator da embalagem e não têm conversão fixa.
 */
public final class UnitConversion {

    public static final int SCALE = 4;
    private static final BigDecimal THOUSAND = new BigDecimal("1000");
    private static final BigDecimal DOZEN = new BigDecimal("12");

    private UnitConversion() {
    }

    /** Converte a quantidade; vazio quando as unidades não são conversíveis (ml → un, por exemplo). */
    public static Optional<BigDecimal> convert(BigDecimal quantity, MeasureUnit from, MeasureUnit to) {
        if (from == to) {
            return Optional.of(quantity);
        }
        BigDecimal result = switch (from) {
            case G -> to == MeasureUnit.KG ? quantity.divide(THOUSAND, SCALE, RoundingMode.HALF_UP) : null;
            case KG -> to == MeasureUnit.G ? quantity.multiply(THOUSAND) : null;
            case ML -> to == MeasureUnit.L ? quantity.divide(THOUSAND, SCALE, RoundingMode.HALF_UP) : null;
            case L -> to == MeasureUnit.ML ? quantity.multiply(THOUSAND) : null;
            case DZ -> to == MeasureUnit.UN ? quantity.multiply(DOZEN) : null;
            case UN -> to == MeasureUnit.DZ ? quantity.divide(DOZEN, SCALE, RoundingMode.HALF_UP) : null;
            default -> null;
        };
        return Optional.ofNullable(result).map(value -> value.setScale(SCALE, RoundingMode.HALF_UP));
    }
}
