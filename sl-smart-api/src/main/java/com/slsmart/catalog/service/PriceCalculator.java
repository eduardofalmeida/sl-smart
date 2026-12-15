package com.slsmart.catalog.service;

import com.slsmart.catalog.domain.DiscountType;
import com.slsmart.catalog.domain.PriceRule;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDateTime;
import java.util.Collection;
import java.util.Comparator;
import java.util.Optional;

/**
 * Preço vigente: promoções não se acumulam; entre as válidas no momento (horário local da loja), vale a
 * que resulta no menor preço, nunca negativo. Promoções que não reduzem o preço são ignoradas.
 */
public final class PriceCalculator {

    private static final BigDecimal HUNDRED = BigDecimal.valueOf(100);

    private PriceCalculator() {
    }

    public record Applied(PriceRule rule, BigDecimal price) {
    }

    public static Optional<Applied> best(BigDecimal basePrice, Collection<PriceRule> candidates, LocalDateTime localNow) {
        return candidates.stream()
                .filter(rule -> rule.isActive() && rule.schedule().isActiveAt(localNow))
                .map(rule -> new Applied(rule, apply(basePrice, rule.getDiscountType(), rule.getDiscountValue())))
                .filter(applied -> applied.price().compareTo(basePrice) < 0)
                .min(Comparator.comparing(Applied::price).thenComparing(applied -> applied.rule().getName()));
    }

    static BigDecimal apply(BigDecimal basePrice, DiscountType type, BigDecimal value) {
        BigDecimal price = switch (type) {
            case PERCENT -> basePrice.multiply(HUNDRED.subtract(value)).divide(HUNDRED, 2, RoundingMode.HALF_UP);
            case AMOUNT -> basePrice.subtract(value);
            case FIXED_PRICE -> value;
        };
        return price.signum() < 0 ? BigDecimal.ZERO.setScale(2) : price.setScale(2, RoundingMode.HALF_UP);
    }
}
