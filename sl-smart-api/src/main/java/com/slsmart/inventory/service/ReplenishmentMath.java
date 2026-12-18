package com.slsmart.inventory.service;

import java.math.BigDecimal;

/** Regra da sugestão de reposição: completar até o estoque-alvo, que é o dobro do mínimo (D-127). */
public final class ReplenishmentMath {

    private ReplenishmentMath() {
    }

    public static BigDecimal target(BigDecimal minStock) {
        return minStock.multiply(BigDecimal.valueOf(2));
    }

    public static BigDecimal suggested(BigDecimal quantity, BigDecimal minStock) {
        BigDecimal suggested = target(minStock).subtract(quantity);
        return suggested.signum() < 0 ? BigDecimal.ZERO : suggested;
    }
}
