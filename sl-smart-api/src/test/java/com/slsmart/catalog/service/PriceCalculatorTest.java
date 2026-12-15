package com.slsmart.catalog.service;

import static org.assertj.core.api.Assertions.assertThat;

import com.slsmart.catalog.domain.DiscountType;
import java.math.BigDecimal;
import org.junit.jupiter.api.Test;

class PriceCalculatorTest {

    @Test
    void applyPercentAmountAndFixedPriceNeverNegative() {
        assertThat(PriceCalculator.apply(new BigDecimal("100.00"), DiscountType.PERCENT, new BigDecimal("20")))
                .isEqualByComparingTo("80.00");
        assertThat(PriceCalculator.apply(new BigDecimal("10.00"), DiscountType.AMOUNT, new BigDecimal("2.50")))
                .isEqualByComparingTo("7.50");
        assertThat(PriceCalculator.apply(new BigDecimal("10.00"), DiscountType.FIXED_PRICE, new BigDecimal("8.00")))
                .isEqualByComparingTo("8.00");
        assertThat(PriceCalculator.apply(new BigDecimal("5.00"), DiscountType.AMOUNT, new BigDecimal("9.00")))
                .isEqualByComparingTo("0.00");
    }
}
