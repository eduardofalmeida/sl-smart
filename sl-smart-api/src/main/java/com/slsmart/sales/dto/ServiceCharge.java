package com.slsmart.sales.dto;

import java.math.BigDecimal;
import java.util.UUID;

/** Taxa de serviço calculada pela comanda e o garçom a quem ela se refere (D-124). */
public record ServiceCharge(BigDecimal amount, UUID waiterId) {

    public static ServiceCharge none() {
        return new ServiceCharge(BigDecimal.ZERO, null);
    }
}
